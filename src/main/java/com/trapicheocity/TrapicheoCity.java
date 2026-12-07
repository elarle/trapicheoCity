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
		// Common initialization (runs on both client and dedicated server).
		LOGGER.info("Trapicheo City worldgen mod initializing.");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
