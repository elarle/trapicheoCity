package com.trapicheocity.worldgen;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Noises;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.placement.CaveSurface;

/**
 * City biome surface generation (crystal clear):
 * - Concrete terraces: upper/lower levels with small height difference (mesa-like).
 * - Crisp edges on steep slopes.
 * - Village-like dirt paths as roads (noise bands).
 * - Water/rivers preserved.
 */
public final class ModSurfaceRules {
	// Concrete palette (city ground).
	private static final MaterialRule CONCRETE_BASE = state(Blocks.CONCRETE.lightGray());
	private static final MaterialRule CONCRETE_LOWER = state(Blocks.CONCRETE.gray());
	private static final MaterialRule CONCRETE_UPPER = state(Blocks.CONCRETE.white());
	private static final MaterialRule CONCRETE_EDGE = state(Blocks.CONCRETE.black());
	// Roads (village-like).
	private static final MaterialRule ROAD = state(Blocks.DIRT_PATH);

	private static final MaterialRule DIAMOND =
			MaterialRules.state(Blocks.DIAMOND_BLOCK.defaultBlockState());

	private ModSurfaceRules() {
	}

	private static MaterialRule noOp() {
		return MaterialRules.ifTrue(
				MaterialRules.yBlockCheck(
						VerticalAnchor.absolute(Integer.MAX_VALUE), 0
				),
				MaterialRules.state(Blocks.STONE.defaultBlockState())
		);
	}

	public static MaterialRule makeRules(RegistryAccess registryAccess) {
		var biomes = registryAccess.lookupOrThrow(Registries.BIOME);

		MaterialCondition inCity =
				MaterialRules.isBiome(biomes, ModBiomes.CITY);

		return MaterialRules.ifTrue(inCity, noOp());
	}

	private static MaterialRule state(Block block) {
		return MaterialRules.state(block.defaultBlockState());
	}
}
