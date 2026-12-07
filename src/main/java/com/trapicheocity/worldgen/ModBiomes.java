package com.trapicheocity.worldgen;

import com.trapicheocity.TrapicheoCity;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;

public class ModBiomes {
	public static final ResourceKey<Biome> CITY = ResourceKey.create(Registries.BIOME, TrapicheoCity.id("city"));

	public static Biome city() {
		return new Biome.BiomeBuilder()
			.hasPrecipitation(false)
			.temperature(0.8F)
			.downfall(0.0F)
			.specialEffects(new BiomeSpecialEffects.Builder()
				.waterColor(4159204)
				.build())
			.mobSpawnSettings(MobSpawnSettings.NO_SPAWNS)
			.generationSettings(BiomeGenerationSettings.EMPTY)
			.build();
	}
}
