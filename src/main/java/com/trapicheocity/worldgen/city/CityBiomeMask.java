package com.trapicheocity.worldgen.city;

import com.trapicheocity.worldgen.ModBiomes;
import net.minecraft.world.level.chunk.ChunkAccess;

public final class CityBiomeMask {
    private final CityConfig config;

    public CityBiomeMask(CityConfig config) {
        this.config = config;
    }

    /** Preserves the existing per-column biome sample (quart coords, fixed sample Y). */
    public boolean isCity(ChunkAccess chunk, int worldX, int worldZ) {
        var biome = chunk.getNoiseBiome(worldX >> 2, config.cityHeight() >> 2, worldZ >> 2);
        return biome.is(ModBiomes.CITY);
    }
}
