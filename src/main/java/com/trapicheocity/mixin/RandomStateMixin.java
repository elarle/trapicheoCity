package com.trapicheocity.mixin;

import com.trapicheocity.worldgen.city.site.CitySites;
import com.trapicheocity.worldgen.city.site.SamplerOwner;
import com.trapicheocity.worldgen.city.site.SnapGuard;
import com.trapicheocity.worldgen.city.site.WorldSites;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Un solo {@link CitySites} por mundo, compartido por todos los hilos de generación. */
@Mixin(RandomState.class)
public abstract class RandomStateMixin implements WorldSites {
    @Unique
    private volatile WorldSites.@Nullable Cached trapicheocity$cached;

    @Override
    public CitySites trapicheocity$sites(BiomeSource source) {
        WorldSites.Cached cached = trapicheocity$cached;
        if (cached == null || cached.source() != source) {
            // sin cerrojo: si dos hilos lo crean a la vez salen iguales (función pura de la semilla)
            cached = new WorldSites.Cached(source, SnapGuard.create(source, (RandomState) (Object) this));
            trapicheocity$cached = cached;
        }
        return cached.sites();
    }

    @Inject(method = "createClimateSampler", at = @At("RETURN"))
    private void trapicheocity$rememberOwner(SamplerContext context, CallbackInfoReturnable<Climate.Sampler> cir) {
        ((SamplerOwner) (Object) cir.getReturnValue()).trapicheocity$setOwner((RandomState) (Object) this);
    }
}
