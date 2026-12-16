package com.trapicheocity.worldgen.city;

import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.WorldGenLevel;

public record DecorationContext(
        WorldGenLevel level,
        ChunkAccess chunk,
        ScatterContext scatterContext,
        CityBiomeMask biomeMask
) {}
