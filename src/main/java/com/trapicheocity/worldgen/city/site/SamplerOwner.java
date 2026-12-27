package com.trapicheocity.worldgen.city.site;

import net.minecraft.world.level.levelgen.RandomState;
import org.jspecify.annotations.Nullable;

/** Lo implementa {@code Climate.Sampler}: de qué mundo es el muestreador, para llegar a sus {@link CitySites}. */
public interface SamplerOwner {
    @Nullable RandomState trapicheocity$owner();

    void trapicheocity$setOwner(RandomState owner);
}
