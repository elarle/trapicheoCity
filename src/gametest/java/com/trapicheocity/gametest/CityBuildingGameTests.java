package com.trapicheocity.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.trapicheocity.TrapicheoCity;
import com.trapicheocity.debug.SpawnAudit;
import com.trapicheocity.worldgen.city.building.BuildingCushions;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Cushion;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Pruebas de los edificios con el motor de verdad: apilan las plantillas reales de cada edificio (todas las familias, bajos
 * y medios, con 1 y 3 medios) y comprueban caminos de aldeano, aparición de monstruos y botín.
 */
public final class CityBuildingGameTests {
    private static final int BASE_Y = 150;
    private static final int SPACING = 32;
    private static final int PER_ROW = 16;
    /** Luz de bloque mínima que se quiere donde cabe un monstruo de pie. */
    private static final int MIN_LOOK = 8;
    /** Ticks que se dejan al motor de luz (va en otro hilo). */
    private static final int LIGHT_DELAY = 200;

    private record Piece(String name, int y) {}

    /** Un edificio apilado en el mundo de pruebas; las celdas son relativas a su origen. */
    private record Stack(ServerLevel level, String label, boolean corner, BlockPos origin, List<Piece> pieces, int roofY) {
        BlockPos at(int[] cell) {
            return origin.offset(cell[0], cell[1], cell[2]);
        }

        /** Columna de la puerta del portal. */
        int doorX() {
            return corner ? 13 : 8;
        }

        /** Columna del vestíbulo sin escalera. */
        int freeX() {
            return corner ? 14 : 9;
        }

        int[] sidewalk() {
            return new int[]{doorX(), 1, 2};
        }

        BoundingBox box() {
            return new BoundingBox(origin.getX(), origin.getY() + 1, origin.getZ(),
                    origin.getX() + 15, origin.getY() + roofY + 4, origin.getZ() + 15);
        }
    }

    // ------------------------------------------------------------------------------------------------------- pruebas

    /** Un aldeano encuentra camino desde la acera a cada piso, a la azotea y a cada celda de aldeano, y de vuelta. */
    @GameTest(maxTicks = 100)
    public void villagersReachEveryFloorBothWays(GameTestHelper helper) {
        JsonObject cells = villagerCells();
        List<String> failures = new ArrayList<>();
        List<Stack> stacks = buildAll(helper.getLevel(), 2000);
        int routes = 0;
        for (Stack stack : stacks) {
            Villager villager = walker(stack.level());
            int[] start = stack.sidewalk();
            for (int[] target : targets(stack, cells)) {
                routes += 2;
                if (!reach(villager, stack, start, target)) failures.add(stack.label() + " SUBE " + Arrays.toString(target));
                if (!reach(villager, stack, target, start)) failures.add(stack.label() + " BAJA " + Arrays.toString(target));
            }
        }
        TrapicheoCity.LOGGER.info("[city-test] caminos: {} pilas, {} rutas, {} fallos", stacks.size(), routes, failures.size());
        stacks.forEach(stack -> forceChunks(stack.level(), stack.origin(), false));
        finish(helper, failures);
    }

    /** Control: con un bloque estorbando en la escalera, la prueba de caminos tiene que fallar (no pasa por pasar). */
    @GameTest(maxTicks = 100)
    public void blockedStairsAreDetected(GameTestHelper helper) {
        List<String> failures = new ArrayList<>();
        int slot = 0;
        for (boolean corner : new boolean[]{false, true}) {
            int stairX = corner ? 12 : 7;
            // sobre el descansillo (el fallo original), sobre el primer peldaño y tapando el último tramo entero
            for (int[] block : new int[][]{{stairX + 1, 5, 8}, {stairX, 3, 6}, {stairX + 1, 5, 7}}) {
                Stack stack = build(helper.getLevel(), "ladrillo", corner ? "esquina" : "middle_plain",
                        corner ? "esquina" : "middle", 1, corner, slotOrigin(6000, slot++));
                Villager villager = walker(stack.level());
                int[] upstairs = {stack.freeX(), 5, 5};
                if (!reach(villager, stack, stack.sidewalk(), upstairs)) failures.add(stack.label() + ": no sube ni sin estorbos (antes de " + Arrays.toString(block) + ")");
                stack.level().setBlock(stack.at(block), Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_CLIENTS);
                if (reach(villager, stack, stack.sidewalk(), upstairs)) {
                    failures.add(stack.label() + ": sube con un bloque en " + Arrays.toString(block));
                }
            }
        }
        finish(helper, failures);
    }

    /** Un aldeano anda de verdad (física del juego, sin saltar) del portal a la azotea y vuelve, en un edificio de cada tipo. */
    @GameTest(maxTicks = 8000)
    public void villagersReallyWalkUpAndDown(GameTestHelper helper) {
        List<Walk> walks = new ArrayList<>();
        for (boolean corner : new boolean[]{false, true}) {
            for (String bajo : bajos(corner)) {
                Stack stack = build(helper.getLevel(), "ladrillo", bajo, corner ? "esquina" : "middle", 1, corner,
                        slotOrigin(8000, walks.size()));
                walks.add(new Walk(stack));
            }
        }
        helper.onEachTick(() -> walks.forEach(Walk::tick));
        helper.succeedWhen(() -> {
            for (Walk walk : walks) helper.assertTrue(walk.done(), walk.describe());
        });
    }

    /** Ninguna celda donde el juego dejaría aparecer un monstruo está a oscuras (ni por debajo de la luz agradable). */
    @GameTest(maxTicks = LIGHT_DELAY + 100)
    public void noMonsterCanSpawn(GameTestHelper helper) {
        List<Stack> stacks = buildAll(helper.getLevel(), 12000);
        helper.runAfterDelay(LIGHT_DELAY, () -> {
            List<String> failures = new ArrayList<>();
            int candidates = 0;
            for (Stack stack : stacks) {
                ServerLevel level = stack.level();
                SpawnAudit.Result result = SpawnAudit.scan(level, stack.box());
                candidates += result.candidates();
                for (BlockPos pos : result.dark()) failures.add(stack.label() + " a oscuras " + pos.subtract(stack.origin()));
                if (result.candidates() == 0) failures.add(stack.label() + ": sin celdas que mirar");
                for (BlockPos pos : BlockPos.betweenClosed(stack.box().minX(), stack.box().minY(), stack.box().minZ(),
                        stack.box().maxX(), stack.box().maxY(), stack.box().maxZ())) {
                    int light = level.getBrightness(LightLayer.BLOCK, pos);
                    if (light > 0 && light < MIN_LOOK && SpawnAudit.fits(level, pos)) {
                        failures.add(stack.label() + " luz " + light + " en " + pos.subtract(stack.origin()));
                    }
                }
                dumpLight(stack);
                forceChunks(level, stack.origin(), false);
            }
            TrapicheoCity.LOGGER.info("[city-test] luz: {} pilas, {} celdas, {} fallos", stacks.size(), candidates, failures.size());
            finish(helper, failures);
        });
    }

    /**
     * Los cojines (entidades de la 26.3) de las plantillas se colocan como lo hace BuildingPlacer, tienen apoyo en el momento y
     * siguen ahí tras el chequeo de supervivencia del motor (cada 100 ticks una entidad sin apoyo se suelta como objeto).
     */
    @GameTest(maxTicks = 400)
    public void cushionsHaveSupportAndSurvive(GameTestHelper helper) {
        List<Stack> stacks = buildAll(helper.getLevel(), 16000);
        List<Stack> sample = new ArrayList<>();
        for (int i = 0; i < stacks.size(); i += 3) sample.add(stacks.get(i));
        List<String> failures = new ArrayList<>();
        int[] total = {0};
        for (Stack stack : sample) {
            ServerLevel level = stack.level();
            StructurePlaceSettings settings = new StructurePlaceSettings().setIgnoreEntities(true);
            for (Piece piece : stack.pieces()) {
                BlockPos at = stack.origin().above(piece.y());
                total[0] += BuildingCushions.spawn(level, TrapicheoCity.id("city/pisos/" + piece.name()), settings, at,
                        new BoundingBox(at.getX(), at.getY(), at.getZ(), at.getX() + 15, at.getY() + 8, at.getZ() + 15));
            }
            for (Cushion cushion : cushions(stack)) {
                if (!cushion.survives()) failures.add(stack.label() + " cojín sin apoyo en " + cushion.position());
            }
        }
        if (total[0] == 0) failures.add("no se ha puesto ningún cojín");
        helper.runAfterDelay(130, () -> {
            for (Stack stack : sample) {
                for (Cushion cushion : cushions(stack)) {
                    if (cushion.isRemoved()) failures.add(stack.label() + " cojín retirado " + cushion.position());
                }
                int alive = cushions(stack).size();
                if (alive == 0) failures.add(stack.label() + ": sin cojines tras el chequeo");
                forceChunks(stack.level(), stack.origin(), false);
            }
            TrapicheoCity.LOGGER.info("[city-test] cojines: {} pilas, {} cojines puestos, {} fallos", sample.size(), total[0], failures.size());
            finish(helper, failures);
        });
    }

    private static List<Cushion> cushions(Stack stack) {
        return stack.level().getEntitiesOfClass(Cushion.class, new AABB(stack.origin().getX(), stack.origin().getY(), stack.origin().getZ(),
                stack.origin().getX() + 16, stack.origin().getY() + stack.roofY() + 4, stack.origin().getZ() + 16));
    }

    /** Las tablas de botín cargan y sus funciones ("modifier") se aplican: salen pilas de más de uno. */
    @GameTest
    public void chestLootAppliesModifiers(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                .create(LootContextParamSets.CHEST);
        List<String> failures = new ArrayList<>();
        for (String name : new String[]{"piso", "tienda", "armeria"}) {
            LootTable table = level.getServer().reloadableRegistries().getLootTable(
                    ResourceKey.create(Registries.LOOT_TABLE, TrapicheoCity.id("chests/" + name)));
            List<ItemStack> items = new ArrayList<>();
            for (int i = 0; i < 200; i++) items.addAll(table.getRandomItems(params));
            if (items.stream().noneMatch(s -> s.getCount() > 1)) failures.add(name + ": sin pilas de más de uno");
        }
        finish(helper, failures);
    }

    // ------------------------------------------------------------------------------------------------------ edificios

    private static String[] bajos(boolean corner) {
        return corner ? new String[]{"esquina", "esquina_b", "esquina_c"}
                : new String[]{"middle_plain", "middle_plain_b", "middle_pasaje", "middle_tienda_panaderia",
                        "middle_tienda_chuches", "middle_tienda_bar", "middle_armeria"};
    }

    private static BlockPos slotOrigin(int zone, int slot) {
        return new BlockPos(zone + (slot % PER_ROW) * SPACING, BASE_Y, zone + (slot / PER_ROW) * SPACING);
    }

    private static List<Stack> buildAll(ServerLevel level, int zone) {
        List<Stack> stacks = new ArrayList<>();
        for (String family : new String[]{"ladrillo", "arena", "blanco", "gris"}) {
            for (boolean corner : new boolean[]{false, true}) {
                for (String bajo : bajos(corner)) {
                    for (int medios : new int[]{1, 3}) {
                        for (String variant : new String[]{"", "_b", "_c"}) {
                            stacks.add(build(level, family, bajo, (corner ? "esquina" : "middle") + variant, medios, corner,
                                    slotOrigin(zone, stacks.size())));
                        }
                    }
                }
            }
        }
        return stacks;
    }

    /** Coloca un edificio como BuildingPlacer: de arriba abajo, sobre una plataforma de piedra. */
    private static Stack build(ServerLevel level, String family, String bajo, String medio, int medios, boolean corner,
                               BlockPos origin) {
        List<Piece> pieces = new ArrayList<>();
        pieces.add(new Piece(family + "_bajo_" + bajo, 0));
        int y = 8;
        for (int i = 0; i < medios; i++, y += 8) pieces.add(new Piece(family + "_medio_" + medio, y));
        pieces.add(new Piece(family + "_azotea_" + (corner ? "esquina" : "middle"), y));
        forceChunks(level, origin, true);
        // El mundo de pruebas es nuevo en cada ejecución (build.gradle), así que a esta altura solo hay aire.
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-2, -1, -2), origin.offset(17, -1, 17))) {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        StructurePlaceSettings settings = new StructurePlaceSettings().setIgnoreEntities(true);
        for (Piece piece : pieces.reversed()) {
            BlockPos at = origin.above(piece.y());
            level.getStructureTemplateManager().get(TrapicheoCity.id("city/pisos/" + piece.name())).orElseThrow()
                    .placeInWorld(level, at, at, settings, RandomSource.create(1L), Block.UPDATE_CLIENTS);
        }
        return new Stack(level, family + "_" + bajo + "_p" + medios + "x" + medio, corner, origin, pieces, y);
    }

    /** Mantiene cargados (o suelta) los chunks de un edificio; soltarlos deja sitio a las demás pruebas. */
    private static void forceChunks(ServerLevel level, BlockPos origin, boolean forced) {
        for (int cx = (origin.getX() >> 4) - 1; cx <= (origin.getX() >> 4) + 1; cx++) {
            for (int cz = (origin.getZ() >> 4) - 1; cz <= (origin.getZ() >> 4) + 1; cz++) level.setChunkForced(cx, cz, forced);
        }
    }

    private static JsonObject villagerCells() {
        try (var in = new InputStreamReader(CityBuildingGameTests.class.getResourceAsStream(
                "/data/trapicheocity/city/chunks/villagers.json"), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<int[]> targets(Stack stack, JsonObject villagers) {
        List<int[]> targets = new ArrayList<>();
        for (int y = 1; y <= stack.roofY() + 1; y += 4) targets.add(new int[]{stack.freeX(), y, 7});
        for (Piece piece : stack.pieces()) {
            JsonObject entry = villagers.getAsJsonObject("city/pisos/" + piece.name());
            if (entry == null) continue;
            for (var element : entry.getAsJsonArray("cells")) {
                JsonArray c = element.getAsJsonArray();
                targets.add(new int[]{c.get(0).getAsInt(), c.get(1).getAsInt() + piece.y(), c.get(2).getAsInt()});
            }
        }
        return targets;
    }

    // ------------------------------------------------------------------------------------------------------- aldeanos

    private static Villager walker(ServerLevel level) {
        Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
        villager.setOnGround(true);
        villager.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(200.0);
        villager.getNavigation().updatePathfinderMaxVisitedNodes();
        return villager;
    }

    private static boolean reach(Villager villager, Stack stack, int[] from, int[] to) {
        villager.setPos(Vec3.atBottomCenterOf(stack.at(from)));
        Path path = villager.getNavigation().createPath(stack.at(to), 0);
        return path != null && path.canReach();
    }

    /**
     * Paseo real del vestíbulo a la azotea y de vuelta siguiendo los tramos de la escalera, sin poder saltar (como un
     * jugador que solo camina): vale si la física del juego deja subir y bajar solo con peldaños.
     */
    private static final class Walk {
        private static final double SPEED = 0.6;
        private final Stack stack;
        private final Villager villager;
        private final List<Vec3> stops = new ArrayList<>();
        private int next;

        private Walk(Stack stack) {
            this.stack = stack;
            int up = stack.freeX() - 2;
            int down = stack.freeX() - 1;
            for (int y = 1; y <= stack.roofY(); y += 4) { // de cada piso al siguiente
                stop(up, y, 5);
                stop(up, y + 2, 8);
                stop(down, y + 2, 8);
                stop(down, y + 4, 5);
            }
            List<Vec3> climb = List.copyOf(stops);
            stops.addAll(climb.reversed());
            this.villager = walker(stack.level());
            villager.setPos(stops.getFirst());
            villager.getBrain().removeAllBehaviors();
            villager.getAttribute(Attributes.JUMP_STRENGTH).setBaseValue(0.0);
            stack.level().addFreshEntity(villager);
        }

        private void stop(int x, int y, int z) {
            stops.add(Vec3.atBottomCenterOf(stack.origin().offset(x, y, z)));
        }

        private void tick() {
            if (done()) return;
            Vec3 target = stops.get(next);
            if (villager.onGround() && villager.position().closerThan(target, 0.3)) {
                next++;
            } else {
                villager.getMoveControl().setWantedPosition(target.x, target.y, target.z, SPEED);
            }
        }

        private boolean done() {
            return next >= stops.size();
        }

        private String describe() {
            return stack.label() + ": punto " + next + " de " + stops.size() + ", parado en "
                    + villager.position().subtract(Vec3.atLowerCornerOf(stack.origin()));
        }
    }

    // -------------------------------------------------------------------------------------------------------- informe

    /** Vuelca la luz del motor (para check_light_engine.py) si se pide con -Dlightdump=true. */
    private static void dumpLight(Stack stack) {
        String folder = System.getProperty("trapicheo.lightdump", "");
        if (folder.isEmpty()) return;
        StringBuilder out = new StringBuilder();
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = 0; y < stack.roofY() + 3; y++) {
            BlockPos pos = stack.origin().offset(x, y, z);
            out.append(x).append(' ').append(y).append(' ').append(z).append(' ')
                    .append(stack.level().getBrightness(LightLayer.BLOCK, pos)).append(' ')
                    .append(BuiltInRegistries.BLOCK.getKey(stack.level().getBlockState(pos).getBlock()).getPath()).append('\n');
        }
        try {
            java.nio.file.Path dir = Files.createDirectories(java.nio.file.Path.of(folder));
            Files.writeString(dir.resolve("light_" + stack.label() + ".txt"), out);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void finish(GameTestHelper helper, List<String> failures) {
        failures.forEach(f -> TrapicheoCity.LOGGER.error("[city-test] FALLO {}", f));
        helper.assertTrue(failures.isEmpty(), failures.size() + " fallos, p. ej. " + failures.stream().limit(3).toList());
        helper.succeed();
    }
}
