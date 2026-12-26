package com.trapicheocity.worldgen.city.config;

import com.mojang.serialization.Codec;

/** Allowed area inside a street chunk for random placements (canonical u,v coordinates). */
public enum StreetZone {
    ANY,
    SIDEWALK,
    CURB,
    ROAD;

    public static final Codec<StreetZone> CODEC = Codec.STRING.xmap(
            s -> StreetZone.valueOf(s.toUpperCase()),
            e -> e.name().toLowerCase());

    public boolean allows(int v, int sidewalkWidth) {
        boolean sidewalk = v < sidewalkWidth || v >= 16 - sidewalkWidth;
        return switch (this) {
            case ANY -> true;
            case SIDEWALK -> sidewalk;
            case CURB -> v == sidewalkWidth - 1 || v == 16 - sidewalkWidth;
            case ROAD -> !sidewalk;
        };
    }
}
