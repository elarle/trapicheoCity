package com.trapicheocity.worldgen.city.building;

import net.minecraft.core.Direction;

import java.util.List;

/** A complete stacked building anchored at the center of its mesa lot. */
public record BuildingPlacement(
        String ruleId,
        String kitId,
        int centerX,
        int baseY,
        int centerZ,
        Direction facing,
        boolean cornerLot,
        int lotIndex,
        List<BuildingPiecePlacement> pieces
) {
    public BuildingPlacement {
        pieces = List.copyOf(pieces);
        if (facing == null) facing = Direction.NORTH;
    }
}
