package com.trapicheocity.worldgen.city.site;

import com.trapicheocity.worldgen.city.CityConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Margen de la ciudad: empalma el borde de la acera (y = altura de ciudad + 1) con el terreno natural en
 * {@link CitySites#MARGIN} bloques, con una curva suave. Rellena de piedra donde el terreno es más bajo y corta donde es más
 * alto; la capa de superficie del motor pone después hierba y tierra. Así no quedan paredes de tierra cruda ni mesetas
 * colgando sobre un valle.
 */
public final class SkirtGenerator {
    private SkirtGenerator() {}

    /** Altura del bloque más alto de la columna en el margen, a {@code d} bloques del núcleo, dado el terreno natural. */
    public static int targetTop(int anchor, int naturalTop, int d) {
        double t = Math.min(1.0, Math.max(0.0, d / (double) CitySites.MARGIN));
        double s = t * t * (3 - 2 * t);
        return (int) Math.round(anchor + (naturalTop - anchor) * s);
    }

    public static void apply(ChunkAccess chunk, CitySites sites, CityConfig config) {
        int anchor = config.cityHeight() + 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = minX + lx;
                int z = minZ + lz;
                int d = sites.distanceToCore(x, z);
                if (d <= 0 || d > CitySites.MARGIN) continue;
                int natural = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, lx, lz) - 1;
                int target = targetTop(anchor, natural, d);
                for (int y = natural + 1; y <= target; y++) {
                    chunk.setBlockState(pos.set(x, y, z), Blocks.STONE.defaultBlockState());
                }
                // sobre el nuevo suelo, el aire (el agua que quedase por encima del nivel del mar se queda donde estaba)
                for (int y = target + 1; y <= natural; y++) {
                    chunk.setBlockState(pos.set(x, y, z), Blocks.AIR.defaultBlockState());
                }
            }
        }
    }
}
