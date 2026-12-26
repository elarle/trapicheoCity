package com.trapicheocity.worldgen.city.config;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;

public record BuildingPieceDef(
        Identifier templateId,
        PieceRole role,
        VariantKind variantKind,
        String variantName
) {
    public static final Codec<BuildingPieceDef> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Identifier.CODEC.fieldOf("template").forGetter(BuildingPieceDef::templateId),
            PieceRole.CODEC.fieldOf("role").forGetter(BuildingPieceDef::role),
            VariantKind.CODEC.optionalFieldOf("variant_kind", VariantKind.ANY).forGetter(BuildingPieceDef::variantKind),
            Codec.STRING.optionalFieldOf("variant", "default").forGetter(BuildingPieceDef::variantName)
    ).apply(inst, BuildingPieceDef::new));

    public BuildingPieceDef {
        if (templateId == null || role == null) throw new IllegalArgumentException("piece template and role required");
        if (variantKind == null) variantKind = VariantKind.ANY;
        if (variantName == null || variantName.isBlank()) variantName = "default";
    }
}
