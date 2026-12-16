package com.trapicheocity.worldgen.city.base;

import com.trapicheocity.worldgen.city.TerrainContext;
import net.minecraft.world.level.block.state.BlockState;

@FunctionalInterface
public interface BaseGenerator {
    BlockState generate(TerrainContext ctx, int worldX, int y, int worldZ);
}
