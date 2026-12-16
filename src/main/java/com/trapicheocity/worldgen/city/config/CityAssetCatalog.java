package com.trapicheocity.worldgen.city.config;

import com.trapicheocity.worldgen.city.asset.AssetCatalog;
import com.trapicheocity.worldgen.city.asset.AssetDefinition;

import java.util.LinkedHashMap;
import java.util.Map;

public final class CityAssetCatalog extends AssetCatalog {
    private final Map<String, AssetDefinition> definitions;

    public CityAssetCatalog(CityEditorConfig config) {
        Map<String, AssetDefinition> map = new LinkedHashMap<>();
        for (StructureDef def : config.structures()) {
            if (!def.enabled()) continue;
            map.put(def.id(), new AssetDefinition(def.templateId(), def.anchor(), def.authoredFacing()));
        }
        this.definitions = Map.copyOf(map);
    }

    @Override
    public AssetDefinition get(String assetId) {
        AssetDefinition def = definitions.get(assetId);
        if (def == null) {
            throw new IllegalArgumentException("Unknown asset id: " + assetId);
        }
        return def;
    }
}
