package com.trapicheocity;

import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TrapicheoCity implements ModInitializer {
	public static final String MOD_ID = "trapicheocity";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		// Biome + worldgen registration is handled via TerraBlender (see ModTerrablender / fabric.mod.json entrypoint).
		LOGGER.info("Trapicheo City worldgen mod initialized (biome: {}:city).", MOD_ID);
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
