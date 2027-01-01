package com.trapicheocity.worldgen.city.site;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Poda de los árboles del margen que asoman a la calle: las copas pueden volar por encima de la acera, pero raíces, ramas y hojas a la
 * altura de una persona se quitan para que se pueda andar. Se llama tras decorar cada chunk del margen, sobre los chunks de
 * ciudad de al lado (dentro de la zona de escritura de la decoración: no carga ninguno).
 */
public final class StreetTrim {
    /** Altura libre sobre la calzada. */
    public static final int CLEARANCE = 6;

    private StreetTrim() {}

    public static void trim(WorldGenLevel level, ChunkPos marginChunk, CitySites sites, int road) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                ChunkPos near = new ChunkPos(marginChunk.x() + dx, marginChunk.z() + dz);
                if (sites.role(near.getMinBlockX() + 8, near.getMinBlockZ() + 8) != CitySites.Role.CORE) continue;
                for (int x = near.getMinBlockX(); x <= near.getMaxBlockX(); x++) {
                    for (int z = near.getMinBlockZ(); z <= near.getMaxBlockZ(); z++) {
                        for (int y = road + 1; y <= road + CLEARANCE; y++) {
                            if (isWildTree(level.getBlockState(pos.set(x, y, z)))) {
                                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                            }
                        }
                    }
                }
            }
        }
    }

    /** Partes de árbol silvestre; el abeto y el roble talados no cuentan: son el pie de las farolas y los árboles del patio. */
    public static boolean isWildTree(BlockState state) {
        if (state.is(BlockTags.LEAVES)) return !state.getValueOrElse(LeavesBlock.PERSISTENT, false);
        return state.is(BlockTags.LOGS) && !state.is(Blocks.SPRUCE_LOG) && !state.is(Blocks.OAK_LOG)
                || state.is(Blocks.MANGROVE_ROOTS) || state.is(Blocks.MUDDY_MANGROVE_ROOTS) || state.is(Blocks.MANGROVE_PROPAGULE)
                || state.is(Blocks.VINE);
    }
}
