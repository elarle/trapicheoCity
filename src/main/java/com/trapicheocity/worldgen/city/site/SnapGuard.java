package com.trapicheocity.worldgen.city.site;

import com.trapicheocity.worldgen.city.CityConfig;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import org.jspecify.annotations.Nullable;

/** Acceso a las {@link CitySites} de un mundo, y guarda para que el mixin del resolvedor no se envuelva a sí mismo. */
public final class SnapGuard {
    private static final ThreadLocal<Boolean> RAW = ThreadLocal.withInitial(() -> false);

    private SnapGuard() {}

    public static boolean raw() {
        return RAW.get();
    }

    /** Resolvedor del mundo sin recortar. */
    private static BiomeResolver rawResolver(BiomeSource source, Climate.Sampler sampler) {
        boolean before = RAW.get();
        RAW.set(true);
        try {
            return source.createResolver(sampler);
        } finally {
            RAW.set(before);
        }
    }

    /** Ciudades del mundo de este generador (compartidas; valen desde cualquier hilo). */
    public static CitySites sites(BiomeSource source, RandomState randomState) {
        return ((WorldSites) (Object) randomState).trapicheocity$sites(source);
    }

    /** Muestreador sin cachés: lo usan varios hilos a la vez. No lee chunks, así que no puede bloquear la generación. */
    public static CitySites create(BiomeSource source, RandomState randomState) {
        Climate.Sampler sampler = randomState.createClimateSampler(SamplerContext.EMPTY_UNCACHED);
        CityConfig config = CityConfig.defaults();
        return new CitySites(config, CityBiomeSnap.probe(rawResolver(source, sampler), sampler, randomState, config.cityHeight() + 8), CitySites.DEFAULT_MIN_CELLS);
    }

    public static @Nullable Holder<Biome> find(BiomeSource source, ResourceKey<Biome> key) {
        for (Holder<Biome> holder : source.possibleBiomes()) {
            if (holder.is(key)) return holder;
        }
        return null;
    }
}
