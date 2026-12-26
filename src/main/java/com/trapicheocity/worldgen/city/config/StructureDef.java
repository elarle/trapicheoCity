package com.trapicheocity.worldgen.city.config;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;

public record StructureDef(
        String id,
        Identifier templateId,
        BlockPos anchor,
        Direction authoredFacing,
        boolean enabled
) {
    public static final Codec<StructureDef> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.STRING.fieldOf("id").forGetter(StructureDef::id),
            Identifier.CODEC.fieldOf("template").forGetter(StructureDef::templateId),
            BlockPos.CODEC.optionalFieldOf("anchor", BlockPos.ZERO).forGetter(StructureDef::anchor),
            Direction.CODEC.optionalFieldOf("authored_facing", Direction.NORTH).forGetter(StructureDef::authoredFacing),
            Codec.BOOL.optionalFieldOf("enabled", true).forGetter(StructureDef::enabled)
    ).apply(inst, StructureDef::new));

    public StructureDef {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("structure id required");
        if (templateId == null) throw new IllegalArgumentException("templateId required");
        if (anchor == null) anchor = BlockPos.ZERO;
        if (authoredFacing == null) authoredFacing = Direction.NORTH;
    }
}
