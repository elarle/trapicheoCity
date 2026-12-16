package com.trapicheocity.worldgen.city;

import com.trapicheocity.worldgen.city.asset.AssetScatter;
import com.trapicheocity.worldgen.city.chunk.CityChunkType;
import com.trapicheocity.worldgen.city.chunk.IntersectionChunk;
import com.trapicheocity.worldgen.city.chunk.MesaChunk;
import com.trapicheocity.worldgen.city.chunk.StreetChunk;
import com.trapicheocity.worldgen.city.config.CityEditorConfig;
import com.trapicheocity.worldgen.city.config.ChunkTypeId;
import com.trapicheocity.worldgen.city.config.ConfiguredScatter;
import com.trapicheocity.worldgen.city.config.PlacementRule;

import java.util.ArrayList;
import java.util.List;

public final class CityChunkTypes {
    private final CityChunkType street;
    private final CityChunkType mesa;
    private final CityChunkType intersection;

    public CityChunkTypes(CityConfig config) {
        this(config, CityEditorConfig.defaults());
    }

    public CityChunkTypes(CityConfig config, CityEditorConfig editorConfig) {
        this.street = StreetChunk.create(config, scatters(editorConfig, ChunkTypeId.STREET));
        this.mesa = MesaChunk.create(config, scatters(editorConfig, ChunkTypeId.MESA));
        this.intersection = IntersectionChunk.create(config, scatters(editorConfig, ChunkTypeId.INTERSECTION));
    }

    private static List<AssetScatter> scatters(CityEditorConfig config, ChunkTypeId type) {
        List<AssetScatter> out = new ArrayList<>();
        for (PlacementRule rule : config.rulesFor(type)) {
            out.add(new ConfiguredScatter(rule.id(), rule));
        }
        return out;
    }

    public CityChunkType street() {
        return street;
    }

    public CityChunkType mesa() {
        return mesa;
    }

    public CityChunkType intersection() {
        return intersection;
    }
}
