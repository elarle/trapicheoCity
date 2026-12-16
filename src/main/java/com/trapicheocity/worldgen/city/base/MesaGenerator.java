package com.trapicheocity.worldgen.city.base;

import com.trapicheocity.worldgen.city.TerrainContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Preserves legacy mesa behavior (including the original top-surface quirk):
 * - y > H+M => air
 * - else if esMeseta(chunkX,chunkZ,y): stone, except surface at H+M-1 is stone bricks
 * - else (road column / outside mesa footprint in this context) => air
 */
public final class MesaGenerator implements BaseGenerator {
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState SURFACE = Blocks.STONE_BRICKS.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    @Override
    public BlockState generate(TerrainContext ctx, int worldX, int y, int worldZ) {
        int h = ctx.config().cityHeight();
        int m = ctx.config().mesaHeight();
        if (y > h + m) {
            return AIR;
        }
        int chunkX = worldX >> 4;
        int chunkZ = worldZ >> 4;
        if (ctx.layout().esMeseta(chunkX, chunkZ, y)) {
            if (y == h + m - 1) {
                return SURFACE;
            }
            return STONE;
        }
        return AIR;
    }
}
