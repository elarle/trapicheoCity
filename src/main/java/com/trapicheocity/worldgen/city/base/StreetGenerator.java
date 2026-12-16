package com.trapicheocity.worldgen.city.base;

import com.trapicheocity.worldgen.city.TerrainContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class StreetGenerator implements BaseGenerator {
    private static final BlockState ACERA = Blocks.SMOOTH_STONE.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    @Override
    public BlockState generate(TerrainContext ctx, int worldX, int y, int worldZ) {
        return ctx.layout().esAcera(worldX, worldZ) ? ACERA : AIR;
    }
}
