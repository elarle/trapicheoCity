package com.trapicheocity.worldgen.city.site;

import net.minecraft.world.level.biome.BiomeSource;

/** Lo implementa {@code RandomState} (uno por dimensión): guarda las {@link CitySites} de su mundo, sin estado estático. */
public interface WorldSites {
    CitySites trapicheocity$sites(BiomeSource source);

    /** Ciudades ya creadas para una fuente de biomas. */
    record Cached(BiomeSource source, CitySites sites) {}
}
