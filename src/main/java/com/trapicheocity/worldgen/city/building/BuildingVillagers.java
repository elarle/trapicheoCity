package com.trapicheocity.worldgen.city.building;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.trapicheocity.worldgen.city.asset.ScatterRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Aldeanos de las piezas de edificio. Las plantillas NBT no llevan entidades; las celdas donde aparece un aldeano y su
 * profesión están en {@code data/trapicheocity/city/chunks/villagers.json} (generado por tools/city_chunks), indexadas por
 * plantilla (celdas en coordenadas de la plantilla, antes de girar). Por defecto son aldeanos verdes (pazguatos), los
 * candidatos a dealer del mod principal; sin nombre ni etiqueta.
 *
 * <p>Convivencia con el mod Trapicheo (sin dependencia dura en ningún sentido): la profesión de una celda es una lista
 * "a|b|c" de ids de texto y sale la primera que exista en el juego ("trapicheo:supplier_tech|minecraft:nitwit": Proveedor
 * si está Trapicheo, aldeano verde si no). Cada elemento puede ser a su vez una rueda "x,y,z": sale el que toca por el turno
 * del edificio ({@link BuildingPlacement#turn}), y así cada ciudad tiene todos los Proveedores. Todos los vecinos llevan la etiqueta {@value #RESIDENT_TAG}, y Trapicheo, si
 * está, les da hogar a los suyos ({@code CityResidents}) y decide quiénes de los verdes son Dealers.</p>
 */
public final class BuildingVillagers {
    private static final String RESOURCE = "/data/trapicheocity/city/chunks/villagers.json";
    private static final String DEFAULT_PROFESSION = "minecraft:nitwit";
    /** Etiqueta de entidad (texto plano) de los vecinos de la ciudad; la lee Trapicheo si está. */
    public static final String RESIDENT_TAG = "trapicheocity:resident";
    private static final Map<String, Entry> ENTRIES = load();

    private record Cell(int x, int y, int z, String profession, double chance) {}

    private record Entry(List<Cell> cells) {}

    private BuildingVillagers() {}

    /** @return las plantillas que llevan aldeanos (ids de la forma {@code city/pisos/<nombre>}) */
    public static java.util.Set<String> templates() {
        return ENTRIES.keySet();
    }

    private static Map<String, Entry> load() {
        Map<String, Entry> map = new HashMap<>();
        try (InputStream in = BuildingVillagers.class.getResourceAsStream(RESOURCE)) {
            if (in == null) return map;
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                JsonObject o = e.getValue().getAsJsonObject();
                double chance = o.has("chance") ? o.get("chance").getAsDouble() : 1.0; // la de la plantilla; una celda puede llevar la suya
                List<Cell> cells = new ArrayList<>();
                for (JsonElement c : o.getAsJsonArray("cells")) {
                    JsonArray a = c.getAsJsonArray();
                    cells.add(new Cell(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(),
                            a.size() > 3 ? a.get(3).getAsString() : DEFAULT_PROFESSION,
                            a.size() > 4 ? a.get(4).getAsDouble() : chance));
                }
                map.put(e.getKey(), new Entry(List.copyOf(cells)));
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot read " + RESOURCE, ex);
        }
        return Map.copyOf(map);
    }

    /**
     * @param spec ids separados por "|" (cada uno puede ser una rueda separada por ",")
     * @param turn turno del edificio
     * @return los ids candidatos, por orden de preferencia
     */
    public static List<String> candidates(String spec, int turn) {
        List<String> ids = new ArrayList<>();
        for (String part : spec.split("\\|")) {
            String[] wheel = part.split(",");
            ids.add(wheel[Math.floorMod(turn, wheel.length)].trim());
        }
        return ids;
    }

    /**
     * @param spec ids separados por "|", sin ruedas
     * @return la primera profesión de la lista que está registrada; si ninguna, el aldeano verde
     */
    public static ResourceKey<VillagerProfession> resolveProfession(String spec) {
        return resolveProfession(spec, 0);
    }

    /**
     * @param spec ids separados por "|" (cada uno puede ser una rueda separada por ",")
     * @param turn turno del edificio
     * @return la primera profesión de la lista que está registrada; si ninguna, el aldeano verde
     */
    public static ResourceKey<VillagerProfession> resolveProfession(String spec, int turn) {
        for (String part : candidates(spec, turn)) {
            Identifier id = Identifier.tryParse(part);
            if (id != null && BuiltInRegistries.VILLAGER_PROFESSION.containsKey(id)) {
                return ResourceKey.create(Registries.VILLAGER_PROFESSION, id);
            }
        }
        return ResourceKey.create(Registries.VILLAGER_PROFESSION, Identifier.parse(DEFAULT_PROFESSION));
    }

    /** Aparece, dentro del chunk actual, cada aldeano de la plantilla (con su probabilidad, determinista). */
    public static void spawn(WorldGenLevel level, Identifier templateId, StructurePlaceSettings settings, BlockPos origin,
                      BoundingBox chunk, long seed, int turn) {
        Entry entry = ENTRIES.get(templateId.getPath());
        if (entry == null) return;
        for (Cell cell : entry.cells()) {
            ResourceKey<VillagerProfession> profession = resolveProfession(cell.profession(), turn);
            BlockPos pos = StructureTemplate.calculateRelativePosition(settings, new BlockPos(cell.x(), cell.y(), cell.z()))
                    .offset(origin);
            if (!chunk.isInside(pos)) continue;
            long h = ScatterRandom.mix64(seed ^ ScatterRandom.mix64(pos.asLong()));
            if (cell.chance() < 1.0 && ((h >>> 11) * 0x1.0p-53) >= cell.chance()) continue;
            Villager villager = EntityTypes.VILLAGER.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
            if (villager == null) continue;
            villager.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            villager.setYRot((h & 3) * 90.0F);
            villager.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.STRUCTURE, null);
            villager.setVillagerData(villager.getVillagerData()
                    .withType(level.registryAccess(), VillagerType.PLAINS)
                    .withProfession(level.registryAccess(), profession));
            villager.addTag(RESIDENT_TAG);
            villager.setPersistenceRequired();
            level.addFreshEntityWithPassengers(villager);
        }
    }
}
