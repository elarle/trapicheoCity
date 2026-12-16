package com.trapicheocity.worldgen;

import com.mojang.datafixers.util.Pair;
import com.trapicheocity.TrapicheoCity;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import terrablender.api.ParameterUtils;
import terrablender.api.Region;
import terrablender.api.RegionType;
import terrablender.api.VanillaParameterOverlayBuilder;

import java.util.function.Consumer;

/**
 * Places trapicheocity:city in the Overworld.
 * Uses inland/flat-ish climate points so terrain reads as leveled terraces, not tall mountains.
 */
public class ModOverworldRegion extends Region {
	public ModOverworldRegion() {
		super(TrapicheoCity.id("overworld"), RegionType.OVERWORLD, 2);
	}

	@Override
	public void addBiomes(Registry<Biome> registry, Consumer<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> mapper) {
		VanillaParameterOverlayBuilder builder = new VanillaParameterOverlayBuilder();

		new ParameterUtils.ParameterPointListBuilder()
			.temperature(ParameterUtils.Temperature.span(ParameterUtils.Temperature.COOL, ParameterUtils.Temperature.HOT))
			.humidity(ParameterUtils.Humidity.span(ParameterUtils.Humidity.DRY, ParameterUtils.Humidity.WET))
			.continentalness(ParameterUtils.Continentalness.MID_INLAND, ParameterUtils.Continentalness.FAR_INLAND) // inland, avoids coasts
			.erosion(ParameterUtils.Erosion.span(ParameterUtils.Erosion.EROSION_2, ParameterUtils.Erosion.EROSION_2)) // flatter terrain
			.depth(ParameterUtils.Depth.SURFACE, ParameterUtils.Depth.FLOOR)
			.weirdness(ParameterUtils.Weirdness.span(ParameterUtils.Weirdness.MID_SLICE_NORMAL_ASCENDING, ParameterUtils.Weirdness.MID_SLICE_NORMAL_DESCENDING))
			.build().forEach(point -> builder.add(point, ModBiomes.CITY));

		builder.build().forEach(mapper);
	}
}
