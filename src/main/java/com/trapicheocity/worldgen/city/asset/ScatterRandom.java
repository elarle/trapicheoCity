package com.trapicheocity.worldgen.city.asset;

public final class ScatterRandom {
    private ScatterRandom() {}

    public static long mix64(long x) {
        x = (x ^ (x >>> 30)) * 0xbf58476d1ce4e5b9L;
        x = (x ^ (x >>> 27)) * 0x94d049bb133111ebL;
        return x ^ (x >>> 31);
    }

    public static long scatterSeed(long worldSeed, int cx, int cz, long salt) {
        long packed = ((long) cx << 32) ^ (cz & 0xffffffffL);
        return mix64(worldSeed ^ mix64(packed) ^ mix64(salt));
    }

    public static long placementSeed(long worldSeed, String scatterId, String assetId, int worldX, int y, int worldZ) {
        long idHash = mix64((scatterId + "\u0000" + assetId).hashCode());
        long packed = ((long) worldX << 32) ^ (worldZ & 0xffffffffL) ^ (y * 0x9e3779b97f4a7c15L);
        return mix64(worldSeed ^ idHash ^ mix64(packed));
    }
}
