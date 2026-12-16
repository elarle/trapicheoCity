package com.trapicheocity.worldgen.city.asset;

import net.minecraft.core.Direction;

public enum Facing {
    FORWARD,
    BACKWARD,
    LEFT,
    RIGHT,
    INWARDS,
    OUTWARDS;

    public static Direction resolveCanonical(Facing facing, int v) {
        return switch (facing) {
            case FORWARD -> Direction.EAST;
            case BACKWARD -> Direction.WEST;
            case LEFT -> Direction.NORTH;
            case RIGHT -> Direction.SOUTH;
            case INWARDS -> v < 8 ? Direction.SOUTH : Direction.NORTH;
            case OUTWARDS -> v < 8 ? Direction.NORTH : Direction.SOUTH;
        };
    }
}
