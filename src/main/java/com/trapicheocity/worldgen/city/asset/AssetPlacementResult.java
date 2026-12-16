package com.trapicheocity.worldgen.city.asset;

import net.minecraft.world.level.levelgen.structure.BoundingBox;

public record AssetPlacementResult(boolean placed, BoundingBox bounds) {
    public static final AssetPlacementResult FAILED = new AssetPlacementResult(false, null);

    public static AssetPlacementResult ok(BoundingBox bounds) {
        return new AssetPlacementResult(true, bounds);
    }
}
