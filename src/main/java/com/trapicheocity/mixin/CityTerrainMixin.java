package com.trapicheocity.mixin;

import com.trapicheocity.worldgen.city.CityGenerator;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

/** Thin adapter: delegates procedural city base generation to the composable engine. */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class CityTerrainMixin {
    @Unique
    private static final CityGenerator CITY_GENERATOR = new CityGenerator();

    @Inject(method = "buildTerrain", at = @At("RETURN"), cancellable = true)
    private void trapicheocity$generateBase(
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        cir.setReturnValue(cir.getReturnValue().thenApply(chunk -> {
            CITY_GENERATOR.generateBase(chunk);
            return chunk;
        }));
    }
}
