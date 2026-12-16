package com.trapicheocity.worldgen.city.base;

import com.trapicheocity.worldgen.city.TerrainContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class ChunkBaseGenerator {
    private final List<GenerationLayer> layers;
    private final List<ColumnOverride> overrides;

    public ChunkBaseGenerator(List<GenerationLayer> layers, List<ColumnOverride> overrides) {
        this.layers = List.copyOf(layers);
        this.overrides = List.copyOf(overrides);
    }

    public void generate(TerrainContext ctx) {
        List<ResolvedLayer> resolved = resolveLayers(ctx);
        validateCoverage(resolved, ctx);

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int startX = ctx.startX();
        int startZ = ctx.startZ();

        for (int localX = 0; localX < 16; localX++) {
            for (int localZ = 0; localZ < 16; localZ++) {
                int worldX = startX + localX;
                int worldZ = startZ + localZ;
                if (!ctx.biomeMask().isCity(ctx.chunk(), worldX, worldZ)) {
                    continue;
                }

                BaseGenerator override = resolveOverride(ctx, worldX, worldZ);
                if (override != null) {
                    // Override owns the full column range.
                    for (int y = ctx.minY(); y < ctx.maxYExclusive(); y++) {
                        pos.set(worldX, y, worldZ);
                        ctx.chunk().setBlockState(pos, override.generate(ctx, worldX, y, worldZ));
                    }
                    continue;
                }

                for (ResolvedLayer layer : resolved) {
                    BaseGenerator gen = layer.generator();
                    for (int y = layer.minY(); y < layer.maxYExclusive(); y++) {
                        pos.set(worldX, y, worldZ);
                        BlockState target = gen.generate(ctx, worldX, y, worldZ);
                        ctx.chunk().setBlockState(pos, target);
                    }
                }
            }
        }
    }

    private BaseGenerator resolveOverride(TerrainContext ctx, int worldX, int worldZ) {
        for (ColumnOverride override : overrides) {
            BaseGenerator resolved = override.resolve(ctx, worldX, worldZ);
            if (resolved != null) {
                return resolved;
            }
        }
        return null;
    }

    private List<ResolvedLayer> resolveLayers(TerrainContext ctx) {
        List<ResolvedLayer> resolved = new ArrayList<>(layers.size());
        for (GenerationLayer layer : layers) {
            int min = clamp(layer.minY().applyAsInt(ctx), ctx.minY(), ctx.maxYExclusive());
            int max = clamp(layer.maxYExclusive().applyAsInt(ctx), ctx.minY(), ctx.maxYExclusive());
            if (max < min) {
                throw new IllegalArgumentException("Inverted generation layer range: [" + min + ", " + max + ")");
            }
            if (min == max) {
                continue; // empty
            }
            resolved.add(new ResolvedLayer(min, max, layer.generator()));
        }
        resolved.sort(Comparator.comparingInt(ResolvedLayer::minY));
        return resolved;
    }

    private static void validateCoverage(List<ResolvedLayer> layers, TerrainContext ctx) {
        if (layers.isEmpty()) {
            return; // explicit: allow empty recipes
        }
        int expected = ctx.minY();
        for (ResolvedLayer layer : layers) {
            if (layer.minY() != expected) {
                throw new IllegalArgumentException("Generation layers must cover range without gaps/overlaps. Expected start "
                        + expected + " but got " + layer.minY() + " (range " + ctx.minY() + ".." + ctx.maxYExclusive() + ")");
            }
            expected = layer.maxYExclusive();
        }
        if (expected != ctx.maxYExclusive()) {
            throw new IllegalArgumentException("Generation layers do not cover full range. Ended at " + expected
                    + " but expected " + ctx.maxYExclusive());
        }
    }

    private static int clamp(int v, int min, int maxExclusive) {
        return Math.max(min, Math.min(maxExclusive, v));
    }

    private record ResolvedLayer(int minY, int maxYExclusive, BaseGenerator generator) {}
}
