package com.trapicheocity.worldgen.city.config;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trapicheocity.TrapicheoCity;
import com.trapicheocity.worldgen.city.CityConfig;
import com.trapicheocity.worldgen.city.asset.Facing;
import com.trapicheocity.worldgen.city.asset.HeightReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record CityEditorConfig(int schemaVersion, List<StructureDef> structures, List<PlacementRule> rules,
                               List<BuildingKitDef> buildingKits, MesaPlan mesaPlan) {
    public static final int CURRENT_SCHEMA = 3;
    public static final Codec<CityEditorConfig> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.INT.optionalFieldOf("schema", CURRENT_SCHEMA).forGetter(CityEditorConfig::schemaVersion),
            StructureDef.CODEC.listOf().optionalFieldOf("structures", List.of()).forGetter(CityEditorConfig::structures),
            PlacementRule.CODEC.listOf().optionalFieldOf("rules", List.of()).forGetter(CityEditorConfig::rules),
            BuildingKitDef.CODEC.listOf().optionalFieldOf("building_kits", List.of()).forGetter(CityEditorConfig::buildingKits),
            MesaPlan.CODEC.optionalFieldOf("mesa_plan", MesaPlan.defaults()).forGetter(CityEditorConfig::mesaPlan)
    ).apply(inst, CityEditorConfig::new));

    public CityEditorConfig(int schemaVersion, List<StructureDef> structures, List<PlacementRule> rules) {
        this(schemaVersion, structures, rules, List.of(), MesaPlan.defaults());
    }

    public CityEditorConfig(int schemaVersion, List<StructureDef> structures, List<PlacementRule> rules,
                            List<BuildingKitDef> buildingKits) {
        this(schemaVersion, structures, rules, buildingKits, MesaPlan.defaults());
    }

    public CityEditorConfig {
        structures = List.copyOf(structures);
        rules = List.copyOf(rules);
        buildingKits = List.copyOf(buildingKits);
        if (mesaPlan == null) mesaPlan = MesaPlan.defaults();
    }

    public static CityEditorConfig defaults() {
        CityConfig city = CityConfig.defaults();
        List<StructureDef> structures = List.of(
                new StructureDef("streetlamp_double", TrapicheoCity.id("city/streetlamp_double"), new BlockPos(3, 0, 1), Direction.NORTH, true),
                new StructureDef("streetlamp_single", TrapicheoCity.id("city/streetlamp_single"), new BlockPos(1, 0, 1), Direction.NORTH, true),
                def("bench", "city/bench"),
                def("bin", "city/bin"),
                def("statue", "city/statue"),
                def("example_building", "city/buildings/example_building")
        );
        List<PlacementRule> rules = new ArrayList<>();
        // Mirrors StreetChunk hardcoded scatters. Farolas de brazo en T sobre la acera (ya no hay bloques de lámpara flotando).
        rules.add(new PlacementRule("street_lamp_3_1", ChunkTypeId.STREET, "streetlamp_double", 3, 1, HeightReference.GROUND, 0, Facing.INWARDS, true));
        rules.add(new PlacementRule("street_lamp_12_1", ChunkTypeId.STREET, "streetlamp_double", 12, 1, HeightReference.GROUND, 0, Facing.INWARDS, true));
        rules.add(new PlacementRule("street_lamp_1_14", ChunkTypeId.STREET, "streetlamp_single", 1, 14, HeightReference.GROUND, 0, Facing.INWARDS, true));
        rules.add(new PlacementRule("street_lamp_7_14", ChunkTypeId.STREET, "streetlamp_double", 7, 14, HeightReference.GROUND, 0, Facing.INWARDS, true));
        rules.add(new PlacementRule("street_lamp_14_14", ChunkTypeId.STREET, "streetlamp_single", 14, 14, HeightReference.GROUND, 0, Facing.OUTWARDS, true));
        rules.add(new PlacementRule("street_bench_4_1", ChunkTypeId.STREET, "bench", 4, 1, HeightReference.GROUND, 0, Facing.INWARDS, true));
        rules.add(new PlacementRule("street_bench_12_14", ChunkTypeId.STREET, "bench", 12, 14, HeightReference.GROUND, 0, Facing.INWARDS, true));
        rules.add(new PlacementRule("street_bin_2_2", ChunkTypeId.STREET, "bin", 2, 2, HeightReference.GROUND, 0, Facing.INWARDS, true));
        rules.add(new PlacementRule("street_statue_3_13", ChunkTypeId.STREET, "statue", 3, 13, HeightReference.GROUND, 0, Facing.INWARDS, true));
        return new CityEditorConfig(CURRENT_SCHEMA, structures, rules, List.of(), MesaPlan.defaults());
    }

    private static StructureDef def(String id, String path) {
        return new StructureDef(id, TrapicheoCity.id(path), BlockPos.ZERO, Direction.NORTH, true);
    }

    public Map<String, StructureDef> structuresById() {
        Map<String, StructureDef> map = new LinkedHashMap<>();
        for (StructureDef def : structures) map.put(def.id(), def);
        return map;
    }

    public Map<String, BuildingKitDef> buildingKitsById() {
        Map<String, BuildingKitDef> map = new LinkedHashMap<>();
        for (BuildingKitDef kit : buildingKits) map.put(kit.id(), kit);
        return map;
    }

    public CityEditorConfig withBuildingKits(List<BuildingKitDef> kits) {
        return new CityEditorConfig(schemaVersion, structures, rules, kits, mesaPlan);
    }

    public CityEditorConfig withKit(BuildingKitDef kit) {
        Map<String, BuildingKitDef> map = buildingKitsById();
        map.put(kit.id(), kit);
        return new CityEditorConfig(schemaVersion, structures, rules, new ArrayList<>(map.values()), mesaPlan);
    }

    public CityEditorConfig withMesaPlan(MesaPlan plan) {
        return new CityEditorConfig(schemaVersion, structures, rules, buildingKits, plan == null ? MesaPlan.defaults() : plan);
    }

    public List<PlacementRule> rulesFor(ChunkTypeId type) {
        List<PlacementRule> out = new ArrayList<>();
        for (PlacementRule rule : rules) {
            if (rule.enabled() && rule.chunkType() == type) out.add(rule);
        }
        return out;
    }

    public CityEditorConfig withStructure(StructureDef def) {
        Map<String, StructureDef> map = structuresById();
        map.put(def.id(), def);
        return new CityEditorConfig(schemaVersion, new ArrayList<>(map.values()), rules, buildingKits, mesaPlan);
    }

    public CityEditorConfig withRule(PlacementRule rule) {
        List<PlacementRule> next = new ArrayList<>();
        boolean replaced = false;
        for (PlacementRule existing : rules) {
            if (existing.id().equals(rule.id())) {
                next.add(rule);
                replaced = true;
            } else {
                next.add(existing);
            }
        }
        if (!replaced) next.add(rule);
        return new CityEditorConfig(schemaVersion, structures, next, buildingKits, mesaPlan);
    }

    public CityEditorConfig withoutRule(String ruleId) {
        List<PlacementRule> next = new ArrayList<>();
        for (PlacementRule existing : rules) {
            if (!existing.id().equals(ruleId)) next.add(existing);
        }
        return new CityEditorConfig(schemaVersion, structures, next, buildingKits, mesaPlan);
    }
}
