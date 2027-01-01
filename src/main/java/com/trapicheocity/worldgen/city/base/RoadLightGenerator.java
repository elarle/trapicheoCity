package com.trapicheocity.worldgen.city.base;

import com.trapicheocity.worldgen.city.TerrainContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Remate de la luz de calles y cruces: las farolas van cada 16 y no llegan a toda la calzada, donde aparecían monstruos de
 * noche. Son bloques de luz (invisibles y sin colisión) sobre la calzada, algo más flojos que las farolas para que estas destaquen.
 */
public final class RoadLightGenerator implements ColumnOverride {
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState LIGHT = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 13);
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    /** Altura de la luz sobre la calzada. */
    public static final int HEIGHT = 2;

    @Override
    public BaseGenerator resolve(TerrainContext ctx, int worldX, int worldZ) {
        if (!isLight(worldX, worldZ)) {
            return null;
        }
        int road = ctx.config().cityHeight();
        return (c, x, y, z) -> y <= road ? STONE : y == road + HEIGHT ? LIGHT : AIR;
    }

    /** Cuatro columnas por chunk, todas de calzada (la acera ocupa 0-2 y 13-15). */
    public static boolean isLight(int worldX, int worldZ) {
        return isLane(worldX & 15) && isLane(worldZ & 15);
    }

    private static boolean isLane(int local) {
        return local == 4 || local == 11;
    }
}
