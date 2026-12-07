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

public class ModOverworldRegion extends Region {
	public ModOverworldRegion() {
		super(TrapicheoCity.id("overworld"), RegionType.OVERWORLD, 10);
	}

	@Override
	public void addBiomes(Registry<Biome> registry, Consumer<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> mapper) {
		VanillaParameterOverlayBuilder builder = new VanillaParameterOverlayBuilder();
		// Broad overlay so the biome is easy to find; notable terrain change is in ModSurfaceRules.
		new ParameterUtils.ParameterPointListBuilder()
			.temperature(ParameterUtils.Temperature.span(ParameterUtils.Temperature.COOL, ParameterUtils.Temperature.WARM))
			.humidity(ParameterUtils.Humidity.span(ParameterUtils.Humidity.DRY, ParameterUtils.Humidity.WET))
			.continentalness(ParameterUtils.Continentalness.INLAND)
			.erosion(ParameterUtils.Erosion.span(ParameterUtils.Erosion.EROSION_0, ParameterUtils.Erosion.EROSION_4))
			.depth(ParameterUtils.Depth.SURFACE, ParameterUtils.Depth.FLOOR)
			.weirdness(ParameterUtils.Weirdness.span(ParameterUtils.Weirdness.MID_SLICE_NORMAL_ASCENDING, ParameterUtils.Weirdness.MID_SLICE_VARIANT_ASCENDING))
			.build().forEach(point -> builder.add(point, ModBiomes.CITY));

		builder.build().forEach(mapper);
	}
}
