package com.trapicheocity.mixin;

import com.trapicheocity.worldgen.ModBiomes;
import com.trapicheocity.worldgen.city.CityConfig;
import com.trapicheocity.worldgen.city.site.CityBiomeSnap;
import com.trapicheocity.worldgen.city.site.CitySites;
import com.trapicheocity.worldgen.city.site.SnapGuard;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Las ciudades son siempre celdas enteras: recorta el bioma city a núcleo + margen (ver {@link CitySites}). */
@Mixin(MultiNoiseBiomeSource.class)
public abstract class CityBiomeSnapMixin {
    @Inject(method = "createResolver", at = @At("RETURN"), cancellable = true)
    private void trapicheocity$snap(Climate.Sampler sampler, CallbackInfoReturnable<BiomeResolver> cir) {
        if (SnapGuard.raw()) return;
        MultiNoiseBiomeSource self = (MultiNoiseBiomeSource) (Object) this;
        cir.setReturnValue(wrap(self, sampler, cir.getReturnValue(), cir.getReturnValue()));
    }

    @Inject(method = "createResolverForChunk", at = @At("RETURN"), cancellable = true)
    private void trapicheocity$snapChunk(Climate.Sampler sampler, int minQuartX, int minQuartY, int minQuartZ,
            int quartSizeX, int quartSizeY, int quartSizeZ, CallbackInfoReturnable<BiomeResolver> cir) {
        if (SnapGuard.raw()) return;
        MultiNoiseBiomeSource self = (MultiNoiseBiomeSource) (Object) this;
        cir.setReturnValue(wrap(self, sampler, cir.getReturnValue(), SnapGuard.rawResolver(self, sampler)));
    }

    private static BiomeResolver wrap(MultiNoiseBiomeSource source, Climate.Sampler sampler, BiomeResolver inner, BiomeResolver full) {
        Holder<Biome> city = SnapGuard.find(source, ModBiomes.CITY);
        Holder<Biome> fallback = SnapGuard.find(source, Biomes.PLAINS);
        if (city == null || fallback == null) return inner; // fuente sin region city (otras dimensiones)
        CityConfig config = CityConfig.defaults();
        CitySites sites = new CitySites(config, CityBiomeSnap.probe(full, sampler, config.cityHeight() + 8));
        return new CityBiomeSnap(inner, sites, city, fallback);
    }
}
