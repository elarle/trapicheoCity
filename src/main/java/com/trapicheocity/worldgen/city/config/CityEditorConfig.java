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

public record CityEditorConfig(int schemaVersion, List<StructureDef> structures, List<PlacementRule> rules) {
    public static final int CURRENT_SCHEMA = 1;
    public static final Codec<CityEditorConfig> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.INT.optionalFieldOf("schema", CURRENT_SCHEMA).forGetter(CityEditorConfig::schemaVersion),
            StructureDef.CODEC.listOf().optionalFieldOf("structures", List.of()).forGetter(CityEditorConfig::structures),
            PlacementRule.CODEC.listOf().optionalFieldOf("rules", List.of()).forGetter(CityEditorConfig::rules)
    ).apply(inst, CityEditorConfig::new));

    public CityEditorConfig {
        structures = List.copyOf(structures);
        rules = List.copyOf(rules);
    }

    public static CityEditorConfig defaults() {
        CityConfig city = CityConfig.defaults();
        List<StructureDef> structures = List.of(
                def("lamp", "city/lamp"),
                def("bench", "city/bench"),
                def("bin", "city/bin"),
                def("statue", "city/statue"),
                def("example_building", "city/buildings/example_building")
        );
        List<PlacementRule> rules = new ArrayList<>();
        // Mirrors StreetChunk hardcoded scatters (Phase 4/5 baseline).
        for (int u : new int[]{0, 7, 8, 15}) {
            for (int v : new int[]{0, 15}) {
                rules.add(new PlacementRule("street_lamp_" + u + "_" + v, ChunkTypeId.STREET, "lamp",
                        u, v, HeightReference.ABSOLUTE, city.lampHeight(), Facing.INWARDS, true));
            }
        }
        rules.add(new PlacementRule("street_bench_4_1", ChunkTypeId.STREET, "bench", 4, 1, HeightReference.GROUND, 0, Facing.INWARDS, true));
        rules.add(new PlacementRule("street_bench_12_14", ChunkTypeId.STREET, "bench", 12, 14, HeightReference.GROUND, 0, Facing.INWARDS, true));
        rules.add(new PlacementRule("street_bin_2_2", ChunkTypeId.STREET, "bin", 2, 2, HeightReference.GROUND, 0, Facing.INWARDS, true));
        rules.add(new PlacementRule("street_statue_3_13", ChunkTypeId.STREET, "statue", 3, 13, HeightReference.GROUND, 0, Facing.INWARDS, true));
        return new CityEditorConfig(CURRENT_SCHEMA, structures, rules);
    }

    private static StructureDef def(String id, String path) {
        return new StructureDef(id, TrapicheoCity.id(path), BlockPos.ZERO, Direction.NORTH, true);
    }

    public Map<String, StructureDef> structuresById() {
        Map<String, StructureDef> map = new LinkedHashMap<>();
        for (StructureDef def : structures) map.put(def.id(), def);
        return map;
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
        return new CityEditorConfig(schemaVersion, new ArrayList<>(map.values()), rules);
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
        return new CityEditorConfig(schemaVersion, structures, next);
    }

    public CityEditorConfig withoutRule(String ruleId) {
        List<PlacementRule> next = new ArrayList<>();
        for (PlacementRule existing : rules) {
            if (!existing.id().equals(ruleId)) next.add(existing);
        }
        return new CityEditorConfig(schemaVersion, structures, next);
    }
}
