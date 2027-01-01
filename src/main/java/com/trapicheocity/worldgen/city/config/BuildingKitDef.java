package com.trapicheocity.worldgen.city.config;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.List;

/** A stackable building family: bajo + repeatable medio pieces + optional azotea. */
public record BuildingKitDef(String id, List<BuildingPieceDef> pieces) {
    public static final Codec<BuildingKitDef> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.STRING.fieldOf("id").forGetter(BuildingKitDef::id),
            BuildingPieceDef.CODEC.listOf().fieldOf("pieces").forGetter(BuildingKitDef::pieces)
    ).apply(inst, BuildingKitDef::new));

    public BuildingKitDef {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("building kit id required");
        pieces = List.copyOf(pieces);
    }

    public List<BuildingPieceDef> pieces(PieceRole role) {
        List<BuildingPieceDef> out = new ArrayList<>();
        for (BuildingPieceDef piece : pieces) {
            if (piece.role() == role) out.add(piece);
        }
        return out;
    }

    public boolean hasRole(PieceRole role) {
        for (BuildingPieceDef piece : pieces) {
            if (piece.role() == role) return true;
        }
        return false;
    }
}
