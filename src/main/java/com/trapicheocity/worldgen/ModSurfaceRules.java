package com.trapicheocity.worldgen;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.placement.CaveSurface;

public final class ModSurfaceRules {
	private static final MaterialRule STONE = state(Blocks.STONE);
	private static final MaterialRule DIAMOND = state(Blocks.DIAMOND_BLOCK);

	private ModSurfaceRules() {
	}

	public static MaterialRule makeRules(RegistryAccess registryAccess) {
		var biomes = registryAccess.lookupOrThrow(Registries.BIOME);
		MaterialCondition atOrAboveWater = MaterialRules.waterBlockCheck(-1, 0);

		// Notable generation change for trapicheocity:city:
		// stone ground with a diamond-block top layer at the surface (rivers/water preserved).
		MaterialRule citySurface = MaterialRules.sequence(
			MaterialRules.ifTrue(atOrAboveWater,
				MaterialRules.sequence(
					MaterialRules.ifTrue(MaterialRules.stoneDepthCheck(0, false, CaveSurface.FLOOR), DIAMOND),
					MaterialRules.ifTrue(MaterialRules.stoneDepthCheck(0, true, CaveSurface.FLOOR), STONE)
				)
			)
		);

		return MaterialRules.sequence(
			MaterialRules.ifTrue(MaterialRules.isBiome(biomes, ModBiomes.CITY), citySurface)
		);
	}

	private static MaterialRule state(Block block) {
		return MaterialRules.state(block.defaultBlockState());
	}
}
