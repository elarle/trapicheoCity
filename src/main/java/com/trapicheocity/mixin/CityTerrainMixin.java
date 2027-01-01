package com.trapicheocity.mixin;

import com.trapicheocity.worldgen.city.CityGenerator;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.jspecify.annotations.Nullable;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

/** Thin adapter: delegates procedural city base generation to the composable engine. */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class CityTerrainMixin {
    @Unique
    private static final CityGenerator CITY_GENERATOR = new CityGenerator();

    @Inject(method = "buildTerrain", at = @At("RETURN"), cancellable = true)
    private void trapicheocity$generateBase(
            ChunkAccess chunkArg, Blender blender, RandomState randomState, StructureManager structureManager,
            BiomeManager biomeManager, @Nullable WorldGenRegion carverBiomeRegion, Set<Holder<Biome>> possibleBiomes,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        var source = ((ChunkGenerator) (Object) this).getBiomeSource();
        cir.setReturnValue(cir.getReturnValue().thenApply(chunk -> {
            CITY_GENERATOR.generateBase(chunk, source, randomState);
            return chunk;
        }));
    }
}
