package com.trapicheocity.worldgen.city.site;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Quita del margen de la ciudad los restos de árboles de vanilla (hojas, troncos, lianas) que el chunk natural de al lado
 * deja caer encima: troncos cortados por la mitad y hojas flotando. Se llama tras decorar cualquier chunk vecino, así que
 * da igual en qué orden se generen.
 */
public final class SkirtCleanup {
    /** Altura máxima de un árbol de vanilla sobre el suelo y lo que se mira por debajo de la copa. */
    private static final int HEIGHT = 40;
    private static final int DEPTH = 56;

    private SkirtCleanup() {}

    public static void clean(WorldGenLevel level, ChunkPos chunk) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                int top = Math.min(level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) + HEIGHT, level.getMaxY());
                for (int y = top; y > top - DEPTH && y > level.getMinY(); y--) {
                    BlockState state = level.getBlockState(pos.set(x, y, z));
                    if (isTreePart(state)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
    }

    private static boolean isTreePart(BlockState state) {
        if (state.is(BlockTags.LEAVES)) return !state.hasProperty(LeavesBlock.PERSISTENT) || !state.getValue(LeavesBlock.PERSISTENT);
        return state.is(BlockTags.LOGS) || state.is(Blocks.VINE) || state.is(Blocks.MANGROVE_ROOTS)
                || state.is(Blocks.MUDDY_MANGROVE_ROOTS) || state.is(Blocks.SNOW);
    }
}
