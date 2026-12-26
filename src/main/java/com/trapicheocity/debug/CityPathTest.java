package com.trapicheocity.debug;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.trapicheocity.TrapicheoCity;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.pathfinder.Path;

import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/**
 * Solo desarrollo ({@code -Dtrapicheo.pathtest=true}, run {@code cityPath}): apila las plantillas reales de cada edificio en el aire,
 * suelta un aldeano de verdad y pide al pathfinding del motor que suba y baje por la escalera hasta cada piso, la azotea
 * y cada celda de aldeano. Escribe PASS/FAIL por pila en el log ({@code [city-path]}).
 */
public final class CityPathTest {
    private static final int BASE_Y = 150;
    private static int fails;
    private static int checks;

    private CityPathTest() {}

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(CityPathTest::run);
    }

    private static void log(String s) {
        TrapicheoCity.LOGGER.info("[city-path] " + s);
    }

    /** Las tablas de botín de los cofres cargan y sus funciones (modifier) se aplican: salen pilas de mas de uno. */
    private static void lootCheck(ServerLevel level) {
        for (String name : new String[]{"piso", "tienda", "armeria"}) {
            var table = level.getServer().reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.LOOT_TABLE, Identifier.parse("trapicheocity:chests/" + name)));
            var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                            net.minecraft.world.phys.Vec3.ZERO)
                    .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
            int items = 0;
            int multi = 0;
            for (int i = 0; i < 200; i++) {
                for (var st : table.getRandomItems(params)) {
                    items++;
                    if (st.getCount() > 1) multi++;
                }
            }
            checks++;
            if (items == 0 || multi == 0) {
                fail("botin " + name + ": items=" + items + " pilas>1=" + multi + " (modifier no se aplica)");
            } else {
                log("PASS botin " + name + " items=" + items + " pilas>1=" + multi);
            }
        }
    }

    private record Piece(String name, int y) {}

    private static void run(MinecraftServer server) {
        try {
            runAll(server);
        } catch (Throwable t) {
            TrapicheoCity.LOGGER.error("[city-path] excepcion", t);
            fails++;
        }
        if (!PENDING.isEmpty()) {
            int[] ticks = {0};
            net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(s -> {
                if (++ticks[0] == 200) {  // el motor de luz va en otro hilo: se le deja tiempo
                    PENDING.forEach(Runnable::run);
                    log("RESULTADO checks=" + checks + " fallos=" + fails);
                    s.halt(false);
                }
            });
            return;
        }
        log("RESULTADO checks=" + checks + " fallos=" + fails);
        server.halt(false);
    }

    private static final List<Runnable> PENDING = new ArrayList<>();

    private static void runAll(MinecraftServer server) throws Exception {
        ServerLevel level = server.overworld();
        JsonObject vill;
        try (var in = new InputStreamReader(CityPathTest.class.getResourceAsStream(
                "/data/trapicheocity/city/chunks/villagers.json"))) {
            vill = JsonParser.parseReader(in).getAsJsonObject();
        }
        lootCheck(level);
        String only = System.getProperty("trapicheo.pathonly", "");
        int slot = 0;
        for (String fam : new String[]{"ladrillo", "arena", "blanco", "gris"}) {
            for (boolean corner : new boolean[]{false, true}) {
                String medio = corner ? "esquina" : "middle";
                String[] bajos = corner ? new String[]{"esquina", "esquina_b", "esquina_c"}
                        : new String[]{"middle_plain", "middle_plain_b", "middle_pasaje", "middle_tienda_panaderia",
                                "middle_tienda_chuches", "middle_tienda_bar", "middle_armeria"};
                for (String bajo : bajos) {
                    for (int nMedio : new int[]{1, 3}) {
                        for (String mv : new String[]{"", "_b", "_c"}) {
                            String label = fam + " " + bajo + " +" + nMedio + "x" + medio + mv;
                            if (!only.isEmpty() && !label.contains(only)) continue;
                            int sx = (slot % 12) * 24;
                            int sz = (slot / 12) * 24;
                            slot++;
                            testStack(level, vill, label, fam, bajo, medio + mv, nMedio, corner, sx, sz);
                        }
                    }
                }
            }
        }
    }

    private static void testStack(ServerLevel level, JsonObject vill, String label, String fam, String bajo, String medio,
                                  int nMedio, boolean corner, int sx, int sz) {
        List<Piece> pieces = new ArrayList<>();
        pieces.add(new Piece(fam + "_bajo_" + bajo, 0));
        int y = 8;
        for (int i = 0; i < nMedio; i++) {
            pieces.add(new Piece(fam + "_medio_" + medio, y));
            y += 8;
        }
        pieces.add(new Piece(fam + "_azotea_" + (corner ? "esquina" : "middle"), y));
        int roofY = y;
        // suelo bajo la pila y chunks cargados
        for (int cx = (sx >> 4) - 1; cx <= (sx >> 4) + 2; cx++) {
            for (int cz = (sz >> 4) - 1; cz <= (sz >> 4) + 2; cz++) {
                level.setChunkForced(cx, cz, true);
                level.getChunk(cx, cz);
            }
        }
        int oy = BASE_Y;
        // despeja y coloca
        for (int x = -2; x < 20; x++) for (int z = -2; z < 20; z++) for (int yy = -1; yy < roofY + 8; yy++) {
            level.setBlock(new BlockPos(sx + x, oy + yy, sz + z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        }
        for (int x = -2; x < 20; x++) for (int z = -2; z < 20; z++) {
            level.setBlock(new BlockPos(sx + x, oy - 1, sz + z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
        }
        StructurePlaceSettings settings = new StructurePlaceSettings().setIgnoreEntities(true);
        List<Piece> topDown = new ArrayList<>(pieces);
        java.util.Collections.reverse(topDown); // como BuildingPlacer: de arriba abajo
        for (Piece p : topDown) {
            var t = level.getStructureTemplateManager().get(Identifier.parse("trapicheocity:city/pisos/" + p.name()));
            if (t.isEmpty()) {
                fail(label + ": falta plantilla " + p.name());
                return;
            }
            BlockPos o = new BlockPos(sx, oy + p.y(), sz);
            t.get().placeInWorld(level, o, o, settings, RandomSource.create(1L), 2);
        }
        if (Boolean.getBoolean("trapicheo.lightdump")) {
            final int top = roofY + 3;
            PENDING.add(() -> dumpLight(level, label, sx, oy, sz, top));
        }
        Villager v = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
        v.setOnGround(true);
        v.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(200.0);
        v.getNavigation().updatePathfinderMaxVisitedNodes();
        int hx = corner ? 13 : 8; // columna de la puerta del portal
        int hxFree = corner ? 14 : 9; // columna del vestibulo sin escalera
        List<int[]> targets = new ArrayList<>();
        for (int f = 1; f <= 2 * (nMedio + 1) ; f++) {
            targets.add(new int[]{hxFree, 4 * f + 1, 7}); // el piso f (f=0 es el suelo)
        }
        targets.add(new int[]{hxFree, roofY + 1, 7});
        targets.add(new int[]{hxFree, roofY + 1, 5});
        for (Piece p : pieces) {
            var cells = vill.getAsJsonObject("city/pisos/" + p.name());
            if (cells == null) continue;
            for (var e : cells.getAsJsonArray("cells")) {
                JsonArray c = e.getAsJsonArray();
                targets.add(new int[]{c.get(0).getAsInt(), c.get(1).getAsInt() + p.y(), c.get(2).getAsInt()});
            }
        }
        int[] start = {hx, 1, 2};
        targets.add(0, new int[]{hx - 2, 1, 2}); // control: dos pasos por la acera
        targets.add(1, new int[]{hxFree, 1, 6}); // control: vestibulo de la planta baja
        if (Boolean.getBoolean("trapicheo.pathprobe")) {
            for (int yy = 1; yy <= 2 * 4 + 2; yy++) {
                StringBuilder sb = new StringBuilder("probe y=" + yy + ":");
                for (int zz = 4; zz <= 10; zz++) {
                    sb.append(" z").append(zz).append("[");
                    for (int xx = hx - 2; xx <= hxFree; xx++) {
                        sb.append(reach(level, v, sx, oy, sz, start, new int[]{xx, yy, zz}) ? '#' : '.');
                    }
                    sb.append("]");
                }
                log(sb.toString());
            }
        }
        boolean okAll = true;
        StringBuilder bad = new StringBuilder();
        for (int[] t : targets) {
            // subir desde la acera y bajar de vuelta
            if (!reach(level, v, sx, oy, sz, start, t)) {
                okAll = false;
                bad.append(" SUBE->").append(java.util.Arrays.toString(t));
            }
            if (!reach(level, v, sx, oy, sz, t, start)) {
                okAll = false;
                bad.append(" BAJA<-").append(java.util.Arrays.toString(t));
            }
        }
        checks++;
        if (okAll) {
            log("PASS " + label);
        } else {
            fail(label + bad);
        }
    }

    /** Escribe la luz de bloque real del motor de cada celda de la pila (para compararla con check_light.py). */
    private static void dumpLight(ServerLevel level, String label, int sx, int oy, int sz, int top) {
        StringBuilder sb = new StringBuilder();
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = 0; y < top; y++) {
            int lv = level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, new BlockPos(sx + x, oy + y, sz + z));
            sb.append(x).append(' ').append(y).append(' ').append(z).append(' ').append(lv).append(' ')
                    .append(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(new BlockPos(sx + x, oy + y, sz + z)).getBlock()).getPath())
                    .append('\n');
        }
        try {
            java.nio.file.Files.writeString(java.nio.file.Path.of("light_" + label.replace(' ', '_').replace('+', 'p') + ".txt"),
                    sb.toString());
        } catch (java.io.IOException e) {
            log("no se pudo escribir la luz: " + e);
        }
    }

    private static boolean reach(ServerLevel level, Villager v, int sx, int oy, int sz, int[] from, int[] to) {
        v.setPos(sx + from[0] + 0.5, oy + from[1], sz + from[2] + 0.5);
        Path p = v.getNavigation().createPath(new BlockPos(sx + to[0], oy + to[1], sz + to[2]), 0);
        return p != null && p.canReach();
    }

    private static void fail(String s) {
        fails++;
        TrapicheoCity.LOGGER.error("[city-path] FAIL " + s);
    }
}
