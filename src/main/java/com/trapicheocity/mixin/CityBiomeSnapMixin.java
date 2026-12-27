package com.trapicheocity.mixin;

import com.trapicheocity.worldgen.ModBiomes;
import com.trapicheocity.worldgen.city.site.CityBiomeSnap;
import com.trapicheocity.worldgen.city.site.CitySites;
import com.trapicheocity.worldgen.city.site.SamplerOwner;
import com.trapicheocity.worldgen.city.site.SnapGuard;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Las ciudades son siempre celdas enteras: el bioma city es solo el núcleo y su franja (ver {@link CitySites}). */
@Mixin(MultiNoiseBiomeSource.class)
public abstract class CityBiomeSnapMixin {
    @Inject(method = "createResolver", at = @At("RETURN"), cancellable = true)
    private void trapicheocity$snap(Climate.Sampler sampler, CallbackInfoReturnable<BiomeResolver> cir) {
        if (SnapGuard.raw()) return;
        MultiNoiseBiomeSource self = (MultiNoiseBiomeSource) (Object) this;
        cir.setReturnValue(wrap(self, sampler, cir.getReturnValue()));
    }

    @Inject(method = "createResolverForChunk", at = @At("RETURN"), cancellable = true)
    private void trapicheocity$snapChunk(Climate.Sampler sampler, int minQuartX, int minQuartY, int minQuartZ,
            int quartSizeX, int quartSizeY, int quartSizeZ, CallbackInfoReturnable<BiomeResolver> cir) {
        if (SnapGuard.raw()) return;
        MultiNoiseBiomeSource self = (MultiNoiseBiomeSource) (Object) this;
        cir.setReturnValue(wrap(self, sampler, cir.getReturnValue()));
    }

    private static BiomeResolver wrap(MultiNoiseBiomeSource source, Climate.Sampler sampler, BiomeResolver inner) {
        Holder<Biome> city = SnapGuard.find(source, ModBiomes.CITY);
        if (city == null) return inner; // fuente sin region city (otras dimensiones)
        RandomState owner = ((SamplerOwner) (Object) sampler).trapicheocity$owner();
        if (owner == null) return inner; // muestreador suelto, sin mundo
        CitySites sites = SnapGuard.sites(source, owner);
        // getNoiseBiome(TargetPoint) mira la lista de Minecraft, sin las regiones de TerraBlender
        return new CityBiomeSnap(inner, sites, city, (x, y, z) -> source.getNoiseBiome(sampler.sample(x, y, z)));
    }
}
