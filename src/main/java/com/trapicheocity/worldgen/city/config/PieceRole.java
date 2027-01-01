package com.trapicheocity.worldgen.city.config;

import com.mojang.serialization.Codec;

public enum PieceRole {
    BAJO,
    MEDIO,
    AZOTEA;

    public static final Codec<PieceRole> CODEC = Codec.STRING.xmap(
            s -> PieceRole.valueOf(s.toUpperCase()),
            e -> e.name().toLowerCase());
}
