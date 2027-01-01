package com.trapicheocity.mixin;

import com.trapicheocity.worldgen.city.site.SnapGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.LakeFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Los lagos (sobre todo los de lava) ocupan 16 x 16 alrededor de su origen: ninguno pegado a una calle. */
@Mixin(LakeFeature.class)
public abstract class LakeFeatureMixin {
    @Unique
    private static final int HALF = 8;
    @Unique
    private static final int GAP = 8;

    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void trapicheocity$awayFromCities(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin,
            CallbackInfoReturnable<Boolean> cir) {
        var sites = SnapGuard.sites(generator.getBiomeSource(), level.getLevel().getChunkSource().randomState());
        if (sites.touches(origin.getX() - HALF, origin.getZ() - HALF, origin.getX() + HALF, origin.getZ() + HALF, GAP)) cir.setReturnValue(false);
    }
}
