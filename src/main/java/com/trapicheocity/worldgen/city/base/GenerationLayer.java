package com.trapicheocity.worldgen.city.base;

import com.trapicheocity.worldgen.city.TerrainContext;

import java.util.function.ToIntFunction;

public record GenerationLayer(
        ToIntFunction<TerrainContext> minY,
        ToIntFunction<TerrainContext> maxYExclusive,
        BaseGenerator generator
) {
    public static GenerationLayer fixed(int min, int maxExclusive, BaseGenerator generator) {
        return new GenerationLayer(ctx -> min, ctx -> maxExclusive, generator);
    }
}
