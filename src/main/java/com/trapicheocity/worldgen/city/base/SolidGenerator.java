package com.trapicheocity.worldgen.city.base;

import com.trapicheocity.worldgen.city.TerrainContext;
import net.minecraft.world.level.block.state.BlockState;

public record SolidGenerator(BlockState state) implements BaseGenerator {
    @Override
    public BlockState generate(TerrainContext ctx, int worldX, int y, int worldZ) {
        return state;
    }
}
