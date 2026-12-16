package com.trapicheocity.worldgen.city;

import net.minecraft.core.Direction;

public final class CityLayout {
    private final CityConfig config;

    public CityLayout(CityConfig config) {
        this.config = config;
    }

    public CityConfig config() {
        return config;
    }

    public boolean chunkEsInterseccion(int chunkX, int chunkZ) {
        return chunkX % config.mesaRange() == 0 && chunkZ % config.mesaRange() == 0;
    }

    public boolean chunkEsCalleX(int chunkX, int chunkZ) {
        return chunkX % config.mesaRange() != 0 && chunkZ % config.mesaRange() == 0;
    }

    public boolean chunkEsCalleZ(int chunkX, int chunkZ) {
        return chunkX % config.mesaRange() == 0 && chunkZ % config.mesaRange() != 0;
    }

    public boolean esCarreteraChunk(int chunkX, int chunkZ) {
        return chunkX % config.mesaRange() == 0 || chunkZ % config.mesaRange() == 0;
    }

    /** Preserves legacy mesa predicate exactly (quirk included): true for mesa interior below H+M. */
    public boolean esMeseta(int chunkX, int chunkZ, int y) {
        return !esCarreteraChunk(chunkX, chunkZ) && y < (config.cityHeight() + config.mesaHeight());
    }

    public boolean esAcera(int worldX, int worldZ) {
        int xInChunk = worldX & 15;
        int zInChunk = worldZ & 15;
        int chunkX = worldX >> 4;
        int chunkZ = worldZ >> 4;

        boolean bordeX = xInChunk < config.aceraWidth() || xInChunk >= 16 - config.aceraWidth();
        boolean bordeZ = zInChunk < config.aceraWidth() || zInChunk >= 16 - config.aceraWidth();

        if (chunkEsInterseccion(chunkX, chunkZ)) {
            return bordeX && bordeZ;
        }
        if (chunkEsCalleZ(chunkX, chunkZ)) {
            return bordeX;
        }
        if (chunkEsCalleX(chunkX, chunkZ)) {
            return bordeZ;
        }
        return false;
    }

    /** Legacy lamp pattern (straight streets only), preserved for parity. */
    public boolean isLamp(int worldX, int worldZ) {
        int lx = worldX & 15;
        int lz = worldZ & 15;
        int cx = worldX >> 4;
        int cz = worldZ >> 4;

        boolean bordeX = lx == 0 || lx == 15;
        boolean bordeZ = lz == 0 || lz == 15;
        boolean patronX = bordeX || lx == 7 || lx == 8;
        boolean patronZ = bordeZ || lz == 7 || lz == 8;

        if (chunkEsCalleX(cx, cz)) {
            return bordeZ && patronX;
        }
        if (chunkEsCalleZ(cx, cz)) {
            return bordeX && patronZ;
        }
        return false;
    }

    public MesaLocal mesaLocal(int worldX, int worldZ) {
        int period = config.periodBlocks();
        int mesaSize = config.mesaSizeBlocks();
        int lx = Math.floorMod(worldX, period) - 16;
        int lz = Math.floorMod(worldZ, period) - 16;
        int dx = Math.min(lx, mesaSize - 1 - lx);
        int dz = Math.min(lz, mesaSize - 1 - lz);
        boolean inside = lx >= 0 && lz >= 0 && lx < mesaSize && lz < mesaSize;
        return new MesaLocal(lx, lz, dx, dz, mesaSize, inside);
    }

    public StairInfo stairInfo(int worldX, int worldZ) {
        MesaLocal m = mesaLocal(worldX, worldZ);
        if (!m.inside()) {
            return StairInfo.NONE;
        }
        int width = config.stairWidth();
        int length = config.stairLength();
        boolean landing = m.dx() < width && m.dz() < width;
        boolean stairX = m.dz() < width && m.dx() >= width && m.dx() < width + length;
        boolean stairZ = m.dx() < width && m.dz() >= width && m.dz() < width + length;
        if (!(landing || stairX || stairZ)) {
            return StairInfo.NONE;
        }

        int height = config.stairBottom();
        Direction direction = null;
        if (landing) {
            height = config.stairBottom();
        } else if (stairX) {
            height += m.dx() - width + 1;
            direction = m.lx() < m.mesaSize() / 2 ? Direction.EAST : Direction.WEST;
        } else { // stairZ
            height += m.dz() - width + 1;
            direction = m.lz() < m.mesaSize() / 2 ? Direction.SOUTH : Direction.NORTH;
        }
        height = Math.min(height, config.stairTop());
        return new StairInfo(true, height, direction);
    }

    public boolean isStair(int worldX, int worldZ) {
        return stairInfo(worldX, worldZ).present();
    }

    /**
     * Deterministic first free Y above the procedural ground. Uses layout math only,
     * so decoration order and previously placed assets cannot affect the result.
     */
    public int groundFreeY(int worldX, int worldZ) {
        StairInfo stair = stairInfo(worldX, worldZ);
        if (stair.present()) {
            return stair.surfaceY() + 1;
        }
        int chunkX = worldX >> 4;
        int chunkZ = worldZ >> 4;
        if (esCarreteraChunk(chunkX, chunkZ)) {
            return esAcera(worldX, worldZ)
                    ? config.cityHeight() + 2
                    : config.cityHeight() + 1;
        }
        return config.cityHeight() + config.mesaHeight();
    }

    public record MesaLocal(int lx, int lz, int dx, int dz, int mesaSize, boolean inside) {}

    public record StairInfo(boolean present, int surfaceY, Direction facing) {
        public static final StairInfo NONE = new StairInfo(false, Integer.MIN_VALUE, null);
    }
}
