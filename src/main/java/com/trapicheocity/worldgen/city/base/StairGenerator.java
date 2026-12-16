package com.trapicheocity.worldgen.city.base;

import com.trapicheocity.worldgen.city.CityLayout;
import com.trapicheocity.worldgen.city.TerrainContext;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Procedural mesa staircases as a column override (preserves legacy geometry/priority). */
public final class StairGenerator implements ColumnOverride {
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState LANDING = Blocks.SMOOTH_STONE.defaultBlockState();

    @Override
    public BaseGenerator resolve(TerrainContext ctx, int worldX, int worldZ) {
        CityLayout.StairInfo info = ctx.layout().stairInfo(worldX, worldZ);
        if (!info.present()) {
            return null;
        }
        final int surfaceY = info.surfaceY();
        final Direction facing = info.facing();
        final BlockState step = (facing == null)
                ? LANDING
                : Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing);
        return (c, x, y, z) -> {
            if (y > surfaceY) return AIR;
            if (y == surfaceY) return step;
            return STONE;
        };
    }
}
