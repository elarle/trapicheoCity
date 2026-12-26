package com.trapicheocity.worldgen.city.config;

import com.mojang.serialization.Codec;

public enum LotType {
    ANY,
    CORNER,
    MIDDLE;

    public static final Codec<LotType> CODEC = Codec.STRING.xmap(
            s -> LotType.valueOf(s.toUpperCase()),
            e -> e.name().toLowerCase());

    public boolean accepts(boolean cornerLot) {
        return this == ANY || (this == CORNER) == cornerLot;
    }
}
