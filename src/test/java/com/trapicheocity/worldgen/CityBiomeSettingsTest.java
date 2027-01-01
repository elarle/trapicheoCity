package com.trapicheocity.worldgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CityBiomeSettingsTest {
	@Test
	void defaultsAreTheWideBiome() {
		CityBiomeSettings d = CityBiomeSettings.defaults();
		assertEquals(3, d.biomeExtent());
		assertEquals(4, d.regionWeight());
		assertEquals(new CityBiomeSettings.Ranges(1, 3, "NEAR_INLAND", "FAR_INLAND",
			"MID_SLICE_NORMAL_ASCENDING", "LOW_SLICE_NORMAL_DESCENDING"), CityBiomeSettings.rangesFor(d.biomeExtent()));
		assertEquals(new CityBiomeSettings.Ranges(2, 2, "MID_INLAND", "FAR_INLAND",
			"MID_SLICE_NORMAL_ASCENDING", "MID_SLICE_NORMAL_DESCENDING"), CityBiomeSettings.rangesFor(1));
	}

	@Test
	void legacyFileWithOldDefaultsIsUpgraded(@TempDir Path dir) throws Exception {
		Path f = dir.resolve("trapicheocity.json");
		Files.writeString(f, "{\"biome_extent\":1,\"region_weight\":2}");
		assertEquals(CityBiomeSettings.defaults(), CityBiomeSettings.loadOrCreate(f));
		assertTrue(Files.readString(f).contains("settings_version"));
		// ya con versión, el 1 / 2 es una elección del usuario
		Files.writeString(f, "{\"settings_version\":2,\"biome_extent\":1,\"region_weight\":2}");
		assertEquals(new CityBiomeSettings(1, 2), CityBiomeSettings.loadOrCreate(f));
	}

	@Test
	void clampsAndFallsBack() {
		assertEquals(5, CityBiomeSettings.parse("{\"biome_extent\":99}").biomeExtent());
		assertEquals(1, CityBiomeSettings.parse("{\"biome_extent\":-4}").biomeExtent());
		assertEquals(10, CityBiomeSettings.parse("{\"region_weight\":50}").regionWeight());
		assertEquals(1, CityBiomeSettings.parse("{\"region_weight\":0}").regionWeight());
		assertEquals(3, CityBiomeSettings.parse("{\"biome_extent\":3.2}").biomeExtent());
		assertEquals(CityBiomeSettings.defaults(), CityBiomeSettings.parse("{\"biome_extent\":\"mucho\"}"));
		assertEquals(CityBiomeSettings.defaults(), CityBiomeSettings.parse("no es json {"));
		assertEquals(CityBiomeSettings.defaults(), CityBiomeSettings.parse("[1,2]"));
	}

	@Test
	void higherLevelsOnlyWiden() {
		for (int l = 2; l <= 5; l++) {
			CityBiomeSettings.Ranges a = CityBiomeSettings.rangesFor(l - 1);
			CityBiomeSettings.Ranges b = CityBiomeSettings.rangesFor(l);
			assertTrue(b.erosionMin() <= a.erosionMin() && b.erosionMax() >= a.erosionMax(), "erosion " + l);
		}
		assertEquals(CityBiomeSettings.rangesFor(5), CityBiomeSettings.rangesFor(50));
		assertEquals(CityBiomeSettings.rangesFor(1), CityBiomeSettings.rangesFor(-3));
		assertEquals(1, CityBiomeSettings.rangesFor(5).erosionMin());
		assertEquals(4, CityBiomeSettings.rangesFor(5).erosionMax());
	}

	@Test
	void createsFileWithDefaultsAndReadsItBack(@TempDir Path dir) throws Exception {
		Path f = dir.resolve("config/trapicheocity.json");
		assertEquals(CityBiomeSettings.defaults(), CityBiomeSettings.loadOrCreate(f));
		assertTrue(Files.isRegularFile(f));
		Files.writeString(f, "{\"biome_extent\":4,\"region_weight\":3}");
		assertEquals(new CityBiomeSettings(4, 3), CityBiomeSettings.loadOrCreate(f));
	}
}
