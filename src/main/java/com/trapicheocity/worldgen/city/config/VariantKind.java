package com.trapicheocity.worldgen.city.config;

import com.mojang.serialization.Codec;

public enum VariantKind {
    ANY,
    CORNER,
    MIDDLE;

    public static final Codec<VariantKind> CODEC = Codec.STRING.xmap(
            s -> VariantKind.valueOf(s.toUpperCase()),
            e -> e.name().toLowerCase());

    public boolean compatibleWith(boolean cornerLot) {
        return this == ANY || (this == CORNER) == cornerLot;
    }

    public static VariantKind fromVariantName(String variantName) {
        String name = variantName == null ? "" : variantName.toLowerCase();
        if (name.startsWith("esquina") || name.startsWith("corner")) return CORNER;
        if (name.startsWith("medio") || name.startsWith("middle")) return MIDDLE;
        return ANY;
    }
}
