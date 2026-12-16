package com.trapicheocity.worldgen.city;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;

public enum ChunkOrientation {
    EAST,
    SOUTH,
    WEST,
    NORTH;

    /** Canonical (u,v) -> local chunk (x,z), both in [0,15]. */
    public int toLocalX(int u, int v) {
        return switch (this) {
            case EAST -> u;
            case SOUTH -> 15 - v;
            case WEST -> 15 - u;
            case NORTH -> v;
        };
    }

    public int toLocalZ(int u, int v) {
        return switch (this) {
            case EAST -> v;
            case SOUTH -> u;
            case WEST -> 15 - v;
            case NORTH -> 15 - u;
        };
    }

    /** Local chunk (x,z) -> canonical (u,v). */
    public int toU(int localX, int localZ) {
        return switch (this) {
            case EAST -> localX;
            case SOUTH -> localZ;
            case WEST -> 15 - localX;
            case NORTH -> 15 - localZ;
        };
    }

    public int toV(int localX, int localZ) {
        return switch (this) {
            case EAST -> localZ;
            case SOUTH -> 15 - localX;
            case WEST -> 15 - localZ;
            case NORTH -> localX;
        };
    }

    public Rotation rotation() {
        return switch (this) {
            case EAST -> Rotation.NONE;
            case SOUTH -> Rotation.CLOCKWISE_90;
            case WEST -> Rotation.CLOCKWISE_180;
            case NORTH -> Rotation.COUNTERCLOCKWISE_90;
        };
    }

    public Direction rotate(Direction direction) {
        return rotation().rotate(direction);
    }
}
