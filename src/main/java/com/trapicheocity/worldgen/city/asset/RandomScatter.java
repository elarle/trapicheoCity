package com.trapicheocity.worldgen.city.asset;

import com.trapicheocity.worldgen.city.ScatterContext;

import java.util.ArrayList;
import java.util.List;

/** Deterministic per-candidate random scatter with explicit probability and max-assets semantics. */
public record RandomScatter(
        String id,
        String assetId,
        double probability,
        int maxAssets,
        long salt,
        HeightReference heightReference,
        int y,
        Facing facing
) implements AssetScatter {
    public RandomScatter {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("id required");
        if (probability < 0.0 || probability > 1.0) throw new IllegalArgumentException("probability must be [0,1]");
        if (maxAssets < 0) throw new IllegalArgumentException("maxAssets must be >= 0");
    }

    @Override
    public List<AssetPlacement> scatter(ScatterContext ctx) {
        List<AssetPlacement> result = new ArrayList<>();
        long seed = ScatterRandom.scatterSeed(ctx.worldSeed(), ctx.chunkX(), ctx.chunkZ(), salt);
        for (int u = 0; u < 16; u++) {
            for (int v = 0; v < 16; v++) {
                long draw = ScatterRandom.mix64(seed ^ ((long) u << 8) ^ v);
                double chance = (draw >>> 11) * (1.0 / (1L << 53));
                if (chance < probability) {
                    result.add(new AssetPlacement(assetId, u, v, heightReference, y, facing));
                    if (result.size() >= maxAssets) return List.copyOf(result);
                }
            }
        }
        return List.copyOf(result);
    }

    @Override
    public String id() {
        return id;
    }
}
