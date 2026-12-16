package com.trapicheocity.worldgen.city;

public record ScatterContext(
        int chunkX,
        int chunkZ,
        ChunkPlan plan,
        CityConfig config,
        CityLayout layout,
        long worldSeed
) {}
