package com.trapicheocity.worldgen.city.asset;

import com.trapicheocity.worldgen.city.ScatterContext;

import java.util.ArrayList;
import java.util.List;

/** Deterministic grid placements in canonical (u,v), phase-derived from global block coordinates. */
public record GridScatter(
        String id,
        String assetId,
        int stepU,
        int stepV,
        int offsetU,
        int offsetV,
        HeightReference heightReference,
        int y,
        Facing facing
) implements AssetScatter {
    public GridScatter {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("id required");
        if (stepU <= 0 || stepV <= 0) throw new IllegalArgumentException("grid steps must be positive");
    }

    @Override
    public List<AssetPlacement> scatter(ScatterContext ctx) {
        List<AssetPlacement> result = new ArrayList<>();
        int startX = ctx.chunkX() * 16;
        int startZ = ctx.chunkZ() * 16;
        for (int u = 0; u < 16; u++) {
            if (Math.floorMod(startX + u - offsetU, stepU) != 0) continue;
            for (int v = 0; v < 16; v++) {
                if (Math.floorMod(startZ + v - offsetV, stepV) != 0) continue;
                result.add(new AssetPlacement(assetId, u, v, heightReference, y, facing));
            }
        }
        return List.copyOf(result);
    }

    @Override
    public String id() {
        return id;
    }
}
