package com.trapicheocity;

import com.trapicheocity.command.CityCommands;
import com.trapicheocity.item.ModItems;
import com.trapicheocity.network.CityPayloads;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TrapicheoCity implements ModInitializer {
	public static final String MOD_ID = "trapicheocity";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModItems.register();
		CityPayloads.registerCommon();
		CityPayloads.registerServerReceivers();
		CityCommands.register();
		com.trapicheocity.worldgen.city.config.CityServerEvents.register();
		LOGGER.info("Trapicheo City initialized (biome: {}:city, editor enabled).", MOD_ID);
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
