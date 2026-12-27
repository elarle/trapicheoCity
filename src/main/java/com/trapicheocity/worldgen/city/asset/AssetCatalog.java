package com.trapicheocity.worldgen.city.asset;

import com.trapicheocity.TrapicheoCity;

import java.util.Map;

public class AssetCatalog {
    private final Map<String, AssetDefinition> definitions;

    public AssetCatalog() {
        this(Map.of(
                "bench", new AssetDefinition(TrapicheoCity.id("city/bench"),
                        net.minecraft.core.BlockPos.ZERO, net.minecraft.core.Direction.NORTH),
                "bin", new AssetDefinition(TrapicheoCity.id("city/bin"),
                        net.minecraft.core.BlockPos.ZERO, net.minecraft.core.Direction.NORTH),
                "statue", new AssetDefinition(TrapicheoCity.id("city/statue"),
                        net.minecraft.core.BlockPos.ZERO, net.minecraft.core.Direction.NORTH),
                // farolas de brazo en T apoyadas en la acera; el ancla es el poste (ver tools/city_chunks/gen_chunks.py)
                "streetlamp_double", new AssetDefinition(TrapicheoCity.id("city/streetlamp_double"),
                        new net.minecraft.core.BlockPos(3, 0, 1), net.minecraft.core.Direction.NORTH),
                "streetlamp_single", new AssetDefinition(TrapicheoCity.id("city/streetlamp_single"),
                        new net.minecraft.core.BlockPos(1, 0, 1), net.minecraft.core.Direction.NORTH)
        ));
    }

    protected AssetCatalog(Map<String, AssetDefinition> definitions) {
        this.definitions = definitions;
    }

    public AssetDefinition get(String assetId) {
        AssetDefinition def = definitions.get(assetId);
        if (def == null) {
            throw new IllegalArgumentException("Unknown asset id: " + assetId);
        }
        return def;
    }
}
