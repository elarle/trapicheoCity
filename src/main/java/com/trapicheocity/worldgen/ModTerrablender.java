package com.trapicheocity.worldgen;

import com.trapicheocity.TrapicheoCity;
import terrablender.api.MaterialRuleManager;
import terrablender.api.Regions;
import terrablender.api.TerraBlenderApi;

public class ModTerrablender implements TerraBlenderApi {
	@Override
	public void onTerraBlenderInitialized() {
		Regions.register(new ModOverworldRegion());
		MaterialRuleManager.addRules(
			MaterialRuleManager.RuleCategory.OVERWORLD,
			TrapicheoCity.MOD_ID,
			ModSurfaceRules::makeRules
		);
	}
}
