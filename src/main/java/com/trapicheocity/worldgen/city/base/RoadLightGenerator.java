package com.trapicheocity.worldgen.city.base;

import com.trapicheocity.worldgen.city.TerrainContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Luz del centro de la calzada de un cruce (2x2): las farolas de las calles no llegan hasta ahí y aparecían monstruos de
 * noche. La luz (linterna marina) va enterrada bajo una rejilla de cobre encerado a ras de calzada, como una alcantarilla
 * iluminada, en vez de un bloque brillante suelto en el suelo.
 */
public final class RoadLightGenerator implements ColumnOverride {
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState LIGHT = Blocks.SEA_LANTERN.defaultBlockState();
    private static final BlockState GRATE = Blocks.COPPER_GRATE.waxed().unaffected().defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    @Override
    public BaseGenerator resolve(TerrainContext ctx, int worldX, int worldZ) {
        if (!isLight(worldX, worldZ)) {
            return null;
        }
        int road = ctx.config().cityHeight();
        return (c, x, y, z) -> y > road ? AIR : y == road ? GRATE : y == road - 1 ? LIGHT : STONE;
    }

    /** Las cuatro columnas centrales del chunk. */
    public static boolean isLight(int worldX, int worldZ) {
        return isCenter(worldX & 15) && isCenter(worldZ & 15);
    }

    private static boolean isCenter(int local) {
        return local == 7 || local == 8;
    }
}
