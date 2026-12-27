package com.trapicheocity.worldgen.city.site;

import com.trapicheocity.worldgen.ModBiomes;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Climate;

/**
 * Envuelve el resolvedor de biomas del mundo: donde {@link CitySites} dice núcleo o margen de ciudad devuelve el bioma city
 * (a todas las alturas) y las regiones city que no son ciudad se rellenan con llanura. El resto, sin tocar.
 */
public final class CityBiomeSnap implements BiomeResolver {
    private final BiomeResolver inner;
    private final CitySites sites;
    private final Holder<Biome> city;
    private final Holder<Biome> fallback;

    public CityBiomeSnap(BiomeResolver inner, CitySites sites, Holder<Biome> city, Holder<Biome> fallback) {
        this.inner = inner;
        this.sites = sites;
        this.city = city;
        this.fallback = fallback;
    }

    @Override
    public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ) {
        if (sites.role((quartX << 2) + 2, (quartZ << 2) + 2) != CitySites.Role.NONE) return city;
        Holder<Biome> biome = inner.getNoiseBiome(quartX, quartY, quartZ);
        return biome.is(ModBiomes.CITY) ? fallback : biome;
    }

    /** Sonda sobre el resolvedor completo (sin recortar) y el muestreador climático. */
    public static CitySites.Probe probe(BiomeResolver full, Climate.Sampler sampler, int sampleY) {
        return new CitySites.Probe() {
            @Override
            public boolean cityRegion(int x, int z) {
                return full.getNoiseBiome(x >> 2, sampleY >> 2, z >> 2).is(ModBiomes.CITY);
            }

            @Override
            public double depth(int x, int z) {
                return Climate.unquantizeCoord(sampler.sample(x >> 2, sampleY >> 2, z >> 2).depth());
            }
        };
    }
}
