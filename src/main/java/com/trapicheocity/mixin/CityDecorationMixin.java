package com.trapicheocity.mixin;

import com.trapicheocity.worldgen.city.CityGenerator;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.StructureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Decoration adapter: runs asset scatters after vanilla biome decoration. */
@Mixin(ChunkGenerator.class)
public abstract class CityDecorationMixin {
    @Unique
    private static final CityGenerator CITY_GENERATOR = new CityGenerator();

    @Inject(method = "applyBiomeDecoration", at = @At("TAIL"))
    private void trapicheocity$decorateCity(
            WorldGenLevel level,
            ChunkAccess chunk,
            StructureManager structureManager,
            CallbackInfo ci) {
        CITY_GENERATOR.decorate(level, chunk, ((ChunkGenerator) (Object) this).getBiomeSource());
    }
}
