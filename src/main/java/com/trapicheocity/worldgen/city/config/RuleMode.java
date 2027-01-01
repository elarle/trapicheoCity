package com.trapicheocity.worldgen.city.config;

import com.mojang.serialization.Codec;

public enum RuleMode {
    FIXED,
    RANDOM,
    BUILDING_MESA;

    public static final Codec<RuleMode> CODEC = Codec.STRING.xmap(
            s -> RuleMode.valueOf(s.toUpperCase()),
            e -> e.name().toLowerCase());
}
