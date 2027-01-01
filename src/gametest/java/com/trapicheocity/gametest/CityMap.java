package com.trapicheocity.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/**
 * Plano cenital (PNG) de un trozo de mundo ya generado, con sombreado de relieve: para mirar a ojo muchas ciudades y semillas
 * sin abrir ventana. Se activa con {@code -Dtrapicheo.map=<carpeta>}.
 */
final class CityMap {
    private static final int SCALE = 4;

    private CityMap() {}

    static void write(ServerLevel level, int minX, int minZ, int size, File file) {
        BufferedImage image = new BufferedImage(size * SCALE, size * SCALE, BufferedImage.TYPE_INT_RGB);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < size; dx++) {
            for (int dz = 0; dz < size; dz++) {
                int x = minX + dx;
                int z = minZ + dz;
                int y = top(level, x, z);
                BlockState state = level.getBlockState(pos.set(x, y, z));
                int rgb = state.getMapColor(level, pos).col;
                double shade = 1.0 + 0.09 * Math.clamp(y - top(level, x - 1, z - 1), -5, 5);
                int color = channel(rgb >> 16, shade) << 16 | channel(rgb >> 8, shade) << 8 | channel(rgb, shade);
                for (int k = 0; k < SCALE * SCALE; k++) {
                    image.setRGB(dx * SCALE + k % SCALE, dz * SCALE + k / SCALE, color);
                }
            }
        }
        try {
            file.getParentFile().mkdirs();
            ImageIO.write(image, "png", file);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int top(ServerLevel level, int x, int z) {
        return level.getChunkSource().getChunk(x >> 4, z >> 4, true).getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
    }

    private static int channel(int value, double shade) {
        return (int) Math.clamp((value & 255) * shade, 0, 255);
    }
}
