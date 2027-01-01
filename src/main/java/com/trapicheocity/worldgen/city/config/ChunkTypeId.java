package com.trapicheocity.worldgen.city.config;

import com.mojang.serialization.Codec;

public enum ChunkTypeId {
    STREET,
    MESA,
    INTERSECTION;

    public static final Codec<ChunkTypeId> CODEC = Codec.STRING.xmap(s -> ChunkTypeId.valueOf(s.toUpperCase()), e -> e.name().toLowerCase());
}
