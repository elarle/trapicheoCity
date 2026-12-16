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
        boolean enabled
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
            Codec.BOOL.optionalFieldOf("enabled", true).forGetter(PlacementRule::enabled)
    ).apply(inst, PlacementRule::new));

    public PlacementRule {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("rule id required");
        if (chunkType == null) throw new IllegalArgumentException("chunkType required");
        if (structureId == null || structureId.isBlank()) throw new IllegalArgumentException("structureId required");
        if (u < 0 || u > 15 || v < 0 || v > 15) throw new IllegalArgumentException("u/v out of range");
        if (heightReference == null) heightReference = HeightReference.GROUND;
        if (facing == null) facing = Facing.INWARDS;
    }

    public PlacementRule withPosition(int newU, int newV) {
        return new PlacementRule(id, chunkType, structureId, newU, newV, heightReference, yOffset, facing, enabled);
    }
}
