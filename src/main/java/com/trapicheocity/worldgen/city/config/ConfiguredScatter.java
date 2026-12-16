package com.trapicheocity.worldgen.city.config;

import com.trapicheocity.worldgen.city.ScatterContext;
import com.trapicheocity.worldgen.city.asset.AssetPlacement;
import com.trapicheocity.worldgen.city.asset.AssetScatter;

import java.util.List;

public record ConfiguredScatter(String id, PlacementRule rule) implements AssetScatter {
    @Override
    public List<AssetPlacement> scatter(ScatterContext ctx) {
        return List.of(new AssetPlacement(rule.structureId(), rule.u(), rule.v(), rule.heightReference(), rule.yOffset(), rule.facing()));
    }
}
