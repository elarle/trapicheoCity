package com.trapicheocity.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.trapicheocity.worldgen.ModBiomes;
import com.trapicheocity.worldgen.city.CityConfig;
import com.trapicheocity.worldgen.city.site.CitySites;
import com.trapicheocity.worldgen.city.site.SnapGuard;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Aldeas, templos, portales en ruinas y demás estructuras de superficie que pisarían una ciudad o su margen no salen: antes quedaban
 * cortadas por las calles. Las enterradas (minas, fortalezas) no se tocan.
 */
@Mixin(ChunkGenerator.class)
public abstract class CityStructuresMixin {
    @ModifyExpressionValue(method = "tryGenerateStructure", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/structure/Structure;generate(Lnet/minecraft/core/Holder;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/core/RegistryAccess;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/world/level/biome/BiomeSource;Lnet/minecraft/world/level/biome/Climate$Sampler;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplateManager;JLnet/minecraft/world/level/ChunkPos;ILnet/minecraft/world/level/LevelHeightAccessor;Ljava/util/function/Predicate;)Lnet/minecraft/world/level/levelgen/structure/StructureStart;"))
    private StructureStart trapicheocity$avoidCities(StructureStart start, @Local(argsOnly = true) RandomState randomState) {
        if (!start.isValid()) return start;
        var source = ((ChunkGenerator) (Object) this).getBiomeSource();
        if (SnapGuard.find(source, ModBiomes.CITY) == null) return start; // otras dimensiones
        int surface = CityConfig.defaults().cityHeight() - 10;
        CitySites sites = SnapGuard.sites(source, randomState);
        for (StructurePiece piece : start.getPieces()) {
            BoundingBox box = piece.getBoundingBox();
            if (box.maxY() >= surface && sites.touches(box.minX(), box.minZ(), box.maxX(), box.maxZ(), CitySites.MARGIN - 8)) {
                return StructureStart.INVALID_START;
            }
        }
        return start;
    }
}
