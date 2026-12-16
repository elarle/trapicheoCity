package com.trapicheocity.worldgen.city.asset;

import com.trapicheocity.worldgen.city.ScatterContext;

import java.util.List;

@FunctionalInterface
public interface AssetScatter {
    List<AssetPlacement> scatter(ScatterContext ctx);

    default String id() {
        return getClass().getSimpleName();
    }
}
