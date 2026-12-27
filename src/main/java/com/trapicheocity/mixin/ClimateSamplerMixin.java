package com.trapicheocity.mixin;

import com.trapicheocity.worldgen.city.site.SamplerOwner;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.RandomState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Climate.Sampler.class)
public abstract class ClimateSamplerMixin implements SamplerOwner {
    @Unique
    private @Nullable RandomState trapicheocity$owner;

    @Override
    public @Nullable RandomState trapicheocity$owner() {
        return trapicheocity$owner;
    }

    @Override
    public void trapicheocity$setOwner(RandomState owner) {
        trapicheocity$owner = owner;
    }
}
