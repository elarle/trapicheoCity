package com.trapicheocity.worldgen.city.site;

import com.trapicheocity.worldgen.city.CityConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntBinaryOperator;

/**
 * Margen de la ciudad: empalma el borde de la acera (y = altura de ciudad + 1) con el terreno natural en
 * {@link CitySites#MARGIN} bloques, con una curva suave. Corre justo después de la capa de superficie del motor (en la 26.3 va dentro
 * de {@code buildTerrain}) y antes de las cuevas: sube o baja la columna <b>con su propia capa</b> (hierba, arena, podzol...), así
 * el suelo sigue siendo el del bioma. Cada columna depende solo de sí misma: da igual el orden en que se generen los chunks.
 */
public final class SkirtGenerator {
    /** Bloques de la capa de superficie que se mueven con la columna. */
    private static final int LAYER = 5;
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState DIRT = Blocks.DIRT.defaultBlockState();
    private static final BlockState GRASS = Blocks.GRASS_BLOCK.defaultBlockState();

    private SkirtGenerator() {}

    /** Altura del bloque más alto de la columna en el margen, a {@code d} bloques del núcleo, dado el terreno natural. */
    public static int targetTop(int anchor, int naturalTop, double d) {
        double t = Math.min(1.0, Math.max(0.0, d / CitySites.MARGIN));
        double s = t * t * (3 - 2 * t);
        return (int) Math.round(anchor + (naturalTop - anchor) * s);
    }

    /**
     * @param surfaceLevel altura aproximada (por debajo) del terreno sin contar cuevas, por columna del mundo: tapa las bocas de cueva
     * @param seaLevel     primera altura sin agua del mar
     */
    public static void apply(ChunkAccess chunk, CitySites sites, CityConfig config, IntBinaryOperator surfaceLevel, int seaLevel) {
        int anchor = config.cityHeight() + 1;
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        if (!sites.touches(minX, minZ, minX + 15, minZ + 15, CitySites.MARGIN)) return;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = minX + lx;
                int z = minZ + lz;
                double d = sites.skirtDistance(x, z);
                if (d <= 0 || d >= CitySites.MARGIN) continue;
                int top = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, lx, lz);
                int natural = Math.max(top, surfaceLevel.applyAsInt(x, z));
                reshape(chunk, pos.set(x, 0, z), top, targetTop(anchor, natural, d), seaLevel);
            }
        }
    }

    private static void reshape(ChunkAccess chunk, BlockPos.MutableBlockPos pos, int top, int target, int seaLevel) {
        List<BlockState> layer = surfaceLayer(chunk, pos, top, target >= seaLevel - 1);
        int surface = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, pos.getX() & 15, pos.getZ() & 15);
        for (int y = Math.min(top, target) - LAYER; y <= Math.max(surface, target); y++) {
            pos.setY(y);
            int depth = target - y;
            if (depth >= layer.size()) {
                BlockState state = chunk.getBlockState(pos);
                if (y > top - LAYER || state.isAir() || !state.getFluidState().isEmpty()) chunk.setBlockState(pos, STONE);
            } else if (depth >= 0) {
                chunk.setBlockState(pos, layer.get(depth));
            } else if (y >= seaLevel || chunk.getBlockState(pos).getFluidState().isEmpty()) {
                // sobre el suelo nuevo, aire; el agua del mar se queda
                chunk.setBlockState(pos, y >= seaLevel ? AIR : Blocks.WATER.defaultBlockState());
            }
        }
    }

    /** La capa natural de la columna, de arriba abajo; donde solo había roca o fondo de agua que ahora queda en seco, hierba y tierra. */
    private static List<BlockState> surfaceLayer(ChunkAccess chunk, BlockPos.MutableBlockPos pos, int top, boolean dry) {
        List<BlockState> layer = new ArrayList<>(LAYER);
        for (int k = 0; k < LAYER; k++) {
            BlockState state = chunk.getBlockState(pos.setY(top - k));
            if (state.isAir() || !state.getFluidState().isEmpty() || state.is(BlockTags.BASE_STONE_OVERWORLD)) break;
            layer.add(state);
        }
        if (layer.isEmpty() || (dry && layer.getFirst().is(Blocks.GRAVEL))) return List.of(dry ? GRASS : DIRT, DIRT, DIRT, DIRT);
        if (dry && layer.getFirst().is(Blocks.DIRT)) layer.set(0, GRASS);
        return layer;
    }
}
