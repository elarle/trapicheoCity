package com.trapicheocity.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.trapicheocity.worldgen.city.CityConfig;
import com.trapicheocity.worldgen.city.site.CitySites;
import com.trapicheocity.worldgen.city.site.SkirtGenerator;
import com.trapicheocity.worldgen.city.site.SnapGuard;
import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

/** El margen de la ciudad: se perfila tras la capa de superficie y las cuevas excavadas después no lo agujerean. */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class CitySkirtMixin {
    @Shadow
    @Final
    private Holder<NoiseGeneratorSettings> settings;

    @Inject(method = "buildSurface", at = @At("TAIL"))
    private void trapicheocity$skirt(ChunkAccess chunk, NoiseChunk noiseChunk, RandomState randomState, BiomeManager biomeManager,
            Set<Holder<Biome>> possibleBiomes, MaterialRule materialRule, CallbackInfo ci) {
        CitySites sites = SnapGuard.sites(((ChunkGenerator) (Object) this).getBiomeSource(), randomState);
        var level = settings.value().aquifers().map(Aquifer.Config::surfaceLevel).orElse(null);
        SkirtGenerator.apply(chunk, sites, CityConfig.defaults(),
                (x, z) -> level == null ? Integer.MIN_VALUE : Mth.floor(noiseChunk.cachingSamplers().sampleValue(level, x, 0, z)),
                settings.value().seaLevel());
    }

    @ModifyExpressionValue(method = "generateCarvers", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/blending/Blender;getCarvingFilter()Lnet/minecraft/world/level/chunk/CarvingMask$Filter;"))
    private CarvingMask.@Nullable Filter trapicheocity$keepSkirt(CarvingMask.@Nullable Filter filter,
            @Local(argsOnly = true) ChunkAccess chunk, @Local(argsOnly = true) RandomState randomState) {
        CitySites sites = SnapGuard.sites(((ChunkGenerator) (Object) this).getBiomeSource(), randomState);
        ChunkPos pos = chunk.getPos();
        int minX = pos.getMinBlockX();
        int minZ = pos.getMinBlockZ();
        if (!sites.touches(minX, minZ, minX + 15, minZ + 15, CitySites.MARGIN)) return filter;
        int floor = CityConfig.defaults().cityHeight() - 24;
        return (x, y, z) -> (y < floor || sites.skirtDistance(minX + x, minZ + z) >= CitySites.MARGIN)
                && (filter == null || filter.test(x, y, z));
    }
}
