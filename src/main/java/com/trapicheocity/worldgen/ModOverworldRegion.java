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
	private final CityBiomeSettings.Ranges ranges;

	public ModOverworldRegion() {
		this(CityBiomeSettings.load());
	}

	public ModOverworldRegion(CityBiomeSettings settings) {
		super(TrapicheoCity.id("overworld"), RegionType.OVERWORLD, settings.regionWeight());
		this.ranges = CityBiomeSettings.rangesFor(settings.biomeExtent());
	}

	@Override
	public void addBiomes(Registry<Biome> registry, Consumer<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> mapper) {
		VanillaParameterOverlayBuilder builder = new VanillaParameterOverlayBuilder();

		new ParameterUtils.ParameterPointListBuilder()
			.temperature(ParameterUtils.Temperature.span(ParameterUtils.Temperature.COOL, ParameterUtils.Temperature.HOT))
			.humidity(ParameterUtils.Humidity.span(ParameterUtils.Humidity.DRY, ParameterUtils.Humidity.WET))
			.continentalness(ParameterUtils.Continentalness.valueOf(ranges.continentalnessMin()), ParameterUtils.Continentalness.valueOf(ranges.continentalnessMax())) // inland, avoids coasts
			.erosion(ParameterUtils.Erosion.span(erosion(ranges.erosionMin()), erosion(ranges.erosionMax()))) // flatter terrain
			.depth(ParameterUtils.Depth.SURFACE, ParameterUtils.Depth.FLOOR)
			.weirdness(ParameterUtils.Weirdness.span(ParameterUtils.Weirdness.valueOf(ranges.weirdnessMin()), ParameterUtils.Weirdness.valueOf(ranges.weirdnessMax())))
			.build().forEach(point -> builder.add(point, ModBiomes.CITY));

		builder.build().forEach(mapper);
	}

	private static ParameterUtils.Erosion erosion(int index) {
		return ParameterUtils.Erosion.valueOf("EROSION_" + index);
	}
}
