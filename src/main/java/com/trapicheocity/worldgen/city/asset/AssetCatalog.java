package com.trapicheocity.worldgen.city.asset;

import com.trapicheocity.TrapicheoCity;

import java.util.Map;

public final class AssetCatalog {
    private final Map<String, AssetDefinition> definitions;

    public AssetCatalog() {
        this.definitions = Map.of(
                "lamp", new AssetDefinition(TrapicheoCity.id("city/lamp"),
                        net.minecraft.core.BlockPos.ZERO, net.minecraft.core.Direction.NORTH),
                "bench", new AssetDefinition(TrapicheoCity.id("city/bench"),
                        net.minecraft.core.BlockPos.ZERO, net.minecraft.core.Direction.NORTH),
                "bin", new AssetDefinition(TrapicheoCity.id("city/bin"),
                        net.minecraft.core.BlockPos.ZERO, net.minecraft.core.Direction.NORTH),
                "statue", new AssetDefinition(TrapicheoCity.id("city/statue"),
                        net.minecraft.core.BlockPos.ZERO, net.minecraft.core.Direction.NORTH)
        );
    }

    public AssetDefinition get(String assetId) {
        AssetDefinition def = definitions.get(assetId);
        if (def == null) {
            throw new IllegalArgumentException("Unknown asset id: " + assetId);
        }
        return def;
    }
}
