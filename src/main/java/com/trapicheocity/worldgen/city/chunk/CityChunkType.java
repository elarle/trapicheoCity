package com.trapicheocity.worldgen.city.chunk;

import com.trapicheocity.worldgen.city.asset.AssetScatter;
import com.trapicheocity.worldgen.city.base.ChunkBaseGenerator;

import java.util.List;
import java.util.Objects;

public abstract class CityChunkType {
    private final ChunkBaseGenerator baseGenerator;
    private final List<AssetScatter> assetScatters;

    protected CityChunkType(ChunkBaseGenerator baseGenerator, List<AssetScatter> assetScatters) {
        this.baseGenerator = Objects.requireNonNull(baseGenerator);
        this.assetScatters = List.copyOf(assetScatters);
    }

    public final ChunkBaseGenerator baseGenerator() {
        return baseGenerator;
    }

    public final List<AssetScatter> assetScatters() {
        return assetScatters;
    }
}
