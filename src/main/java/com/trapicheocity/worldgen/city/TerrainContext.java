package com.trapicheocity.worldgen.city;

import net.minecraft.world.level.chunk.ChunkAccess;

public record TerrainContext(
        ChunkAccess chunk,
        ChunkPlan plan,
        CityConfig config,
        CityLayout layout,
        CityBiomeMask biomeMask
) {
    public int minY() {
        return chunk.getMinY();
    }

    public int maxYExclusive() {
        return minY() + chunk.getHeight();
    }

    public int startX() {
        return chunk.getPos().getMinBlockX();
    }

    public int startZ() {
        return chunk.getPos().getMinBlockZ();
    }
}
