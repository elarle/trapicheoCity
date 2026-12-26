package com.trapicheocity.worldgen.city.config;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trapicheocity.worldgen.city.asset.Facing;
import com.trapicheocity.worldgen.city.asset.HeightReference;

public record PlacementRule(
        String id,
        ChunkTypeId chunkType,
        String structureId,
        int u,
        int v,
        HeightReference heightReference,
        int yOffset,
        Facing facing,
        boolean enabled,
        RuleMode mode,
        StreetZone zone,
        int minPerChunk,
        int maxPerChunk,
        int minBuildings,
        int maxBuildings,
        int minFloors,
        int maxFloors,
        LotType lotType
) {
    public static final Codec<PlacementRule> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.STRING.fieldOf("id").forGetter(PlacementRule::id),
            ChunkTypeId.CODEC.fieldOf("chunk_type").forGetter(PlacementRule::chunkType),
            Codec.STRING.fieldOf("structure").forGetter(PlacementRule::structureId),
            Codec.INT.fieldOf("u").forGetter(PlacementRule::u),
            Codec.INT.fieldOf("v").forGetter(PlacementRule::v),
            Codec.STRING.xmap(s -> HeightReference.valueOf(s.toUpperCase()), e -> e.name().toLowerCase())
                    .optionalFieldOf("height", HeightReference.GROUND).forGetter(PlacementRule::heightReference),
            Codec.INT.optionalFieldOf("y", 0).forGetter(PlacementRule::yOffset),
            Codec.STRING.xmap(s -> Facing.valueOf(s.toUpperCase()), e -> e.name().toLowerCase())
                    .optionalFieldOf("facing", Facing.INWARDS).forGetter(PlacementRule::facing),
            Codec.BOOL.optionalFieldOf("enabled", true).forGetter(PlacementRule::enabled),
            RuleMode.CODEC.optionalFieldOf("mode", RuleMode.FIXED).forGetter(PlacementRule::mode),
            RandomSettings.CODEC.optionalFieldOf("random", new RandomSettings(StreetZone.ANY, 1, 2))
                    .forGetter(r -> new RandomSettings(r.zone(), r.minPerChunk(), r.maxPerChunk())),
            Codec.INT.optionalFieldOf("min_buildings", 1).forGetter(PlacementRule::minBuildings),
            Codec.INT.optionalFieldOf("max_buildings", 2).forGetter(PlacementRule::maxBuildings),
            Codec.INT.optionalFieldOf("min_floors", 0).forGetter(PlacementRule::minFloors),
            Codec.INT.optionalFieldOf("max_floors", 2).forGetter(PlacementRule::maxFloors),
            LotType.CODEC.optionalFieldOf("lot_type", LotType.ANY).forGetter(PlacementRule::lotType)
    ).apply(inst, (id, chunkType, structureId, u, v, height, y, facing, enabled, mode, random,
                   minBuildings, maxBuildings, minFloors, maxFloors, lotType) -> new PlacementRule(
            id, chunkType, structureId, u, v, height, y, facing, enabled, mode,
            random.zone(), random.minPerChunk(), random.maxPerChunk(),
            minBuildings, maxBuildings, minFloors, maxFloors, lotType)));

    public record RandomSettings(StreetZone zone, int minPerChunk, int maxPerChunk) {
        public static final Codec<RandomSettings> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                StreetZone.CODEC.optionalFieldOf("zone", StreetZone.ANY).forGetter(RandomSettings::zone),
                Codec.INT.optionalFieldOf("min_per_chunk", 1).forGetter(RandomSettings::minPerChunk),
                Codec.INT.optionalFieldOf("max_per_chunk", 2).forGetter(RandomSettings::maxPerChunk)
        ).apply(inst, RandomSettings::new));

        public RandomSettings {
            if (zone == null) zone = StreetZone.ANY;
            minPerChunk = Math.max(0, minPerChunk);
            maxPerChunk = Math.max(minPerChunk, maxPerChunk);
        }
    }

    /** Backwards-compatible constructor for legacy fixed rules. */
    public PlacementRule(String id, ChunkTypeId chunkType, String structureId, int u, int v,
                         HeightReference heightReference, int yOffset, Facing facing, boolean enabled) {
        this(id, chunkType, structureId, u, v, heightReference, yOffset, facing, enabled,
                RuleMode.FIXED, StreetZone.ANY, 1, 2, 1, 2, 0, 2, LotType.ANY);
    }

    public PlacementRule {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("rule id required");
        if (chunkType == null) throw new IllegalArgumentException("chunkType required");
        if (structureId == null || structureId.isBlank()) throw new IllegalArgumentException("structureId required");
        if (u < 0 || u > 15 || v < 0 || v > 15) throw new IllegalArgumentException("u/v out of range");
        if (heightReference == null) heightReference = HeightReference.GROUND;
        if (facing == null) facing = Facing.INWARDS;
        if (mode == null) mode = RuleMode.FIXED;
        if (zone == null) zone = StreetZone.ANY;
        if (lotType == null) lotType = LotType.ANY;
        minPerChunk = Math.max(0, minPerChunk);
        maxPerChunk = Math.max(minPerChunk, maxPerChunk);
        minBuildings = Math.max(0, minBuildings);
        maxBuildings = Math.max(minBuildings, maxBuildings);
        minFloors = Math.max(0, minFloors);
        maxFloors = Math.max(minFloors, maxFloors);
    }

    public PlacementRule withPosition(int newU, int newV) {
        return new PlacementRule(id, chunkType, structureId, newU, newV, heightReference, yOffset, facing, enabled,
                mode, zone, minPerChunk, maxPerChunk, minBuildings, maxBuildings, minFloors, maxFloors, lotType);
    }
}
