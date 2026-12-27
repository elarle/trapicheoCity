package com.trapicheocity.worldgen.city.site;

import com.trapicheocity.worldgen.city.CityConfig;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * Evita que el mixin del resolvedor se envuelva a sí mismo cuando se pide el resolvedor sin recortar, y reúne las
 * rutas para construir un {@link CitySites} desde un generador (etapa de terreno y de decoración).
 */
public final class SnapGuard {
    private static final ThreadLocal<Boolean> RAW = ThreadLocal.withInitial(() -> false);

    private SnapGuard() {}

    public static boolean raw() {
        return RAW.get();
    }

    /** Resolvedor del mundo sin recortar. */
    public static BiomeResolver rawResolver(BiomeSource source, Climate.Sampler sampler) {
        boolean before = RAW.get();
        RAW.set(true);
        try {
            return source.createResolver(sampler);
        } finally {
            RAW.set(before);
        }
    }

    /** Ciudades del mundo de este generador (muestreador sin cachés: sirve desde cualquier hilo). */
    public static CitySites sites(BiomeSource source, RandomState randomState) {
        Climate.Sampler sampler = randomState.createClimateSampler(SamplerContext.EMPTY_UNCACHED);
        CityConfig config = CityConfig.defaults();
        return new CitySites(config, CityBiomeSnap.probe(rawResolver(source, sampler), sampler, config.cityHeight() + 8));
    }

    public static Holder<Biome> find(BiomeSource source, net.minecraft.resources.ResourceKey<Biome> key) {
        for (Holder<Biome> holder : source.possibleBiomes()) {
            if (holder.is(key)) return holder;
        }
        return null;
    }
}
