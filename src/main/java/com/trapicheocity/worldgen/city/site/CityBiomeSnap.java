package com.trapicheocity.worldgen.city.site;

import com.trapicheocity.mixin.RandomStateAccessor;
import com.trapicheocity.worldgen.ModBiomes;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * Envuelve el resolvedor de biomas del mundo: en el núcleo de las ciudades (y una franja estrecha) devuelve el bioma city a todas
 * las alturas; donde la región city no es ciudad devuelve el bioma que Minecraft pondría con ese mismo clima, así que no
 * quedan parches cuadrados de otro bioma alrededor. El resto, sin tocar.
 */
public final class CityBiomeSnap implements BiomeResolver {
    private final BiomeResolver inner;
    private final CitySites sites;
    private final Holder<Biome> city;
    private final BiomeResolver vanilla;
    /** Última columna mirada (se piden de abajo arriba). Inmutable: si dos hilos se pisan, como mucho se recalcula. */
    private Column last;

    private record Column(int quartX, int quartZ, boolean city) {}

    public CityBiomeSnap(BiomeResolver inner, CitySites sites, Holder<Biome> city, BiomeResolver vanilla) {
        this.inner = inner;
        this.sites = sites;
        this.city = city;
        this.vanilla = vanilla;
    }

    @Override
    public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ) {
        Column column = last;
        if (column == null || column.quartX != quartX || column.quartZ != quartZ) {
            column = new Column(quartX, quartZ, sites.cityBiome((quartX << 2) + 2, (quartZ << 2) + 2));
            last = column;
        }
        if (column.city) return city;
        Holder<Biome> biome = inner.getNoiseBiome(quartX, quartY, quartZ);
        return biome.is(ModBiomes.CITY) ? vanilla.getNoiseBiome(quartX, quartY, quartZ) : biome;
    }

    /** Sonda sobre el resolvedor completo (sin recortar) y el muestreador climático. */
    public static CitySites.Probe probe(BiomeResolver full, Climate.Sampler sampler, RandomState randomState, int sampleY) {
        DensityFunction density = ((RandomStateAccessor) (Object) randomState).trapicheocity$router().finalDensity();
        return new CitySites.Probe() {
            @Override
            public boolean cityRegion(int x, int z) {
                return full.getNoiseBiome(x >> 2, sampleY >> 2, z >> 2).is(ModBiomes.CITY);
            }

            @Override
            public double depth(int x, int z) {
                return Climate.unquantizeCoord(sampler.sample(x >> 2, sampleY >> 2, z >> 2).depth());
            }

            @Override
            public boolean solid(int x, int y, int z) {
                return randomState.getSampler(density).sampleValue(SamplerContext.EMPTY_UNCACHED, x, y, z) > 0;
            }
        };
    }
}
