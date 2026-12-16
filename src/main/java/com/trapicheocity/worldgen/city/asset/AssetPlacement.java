package com.trapicheocity.worldgen.city.asset;

import java.util.Objects;

public record AssetPlacement(
        String assetId,
        int u,
        int v,
        HeightReference heightReference,
        int y,
        Facing facing
) {
    public AssetPlacement {
        Objects.requireNonNull(assetId, "assetId");
        Objects.requireNonNull(heightReference, "heightReference");
        Objects.requireNonNull(facing, "facing");
        if (u < 0 || u > 15 || v < 0 || v > 15) {
            throw new IllegalArgumentException("Asset placement u/v must be in [0,15]: u=" + u + " v=" + v);
        }
    }
}
