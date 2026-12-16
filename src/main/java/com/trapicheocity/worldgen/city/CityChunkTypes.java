package com.trapicheocity.worldgen.city;

import com.trapicheocity.worldgen.city.chunk.CityChunkType;
import com.trapicheocity.worldgen.city.chunk.IntersectionChunk;
import com.trapicheocity.worldgen.city.chunk.MesaChunk;
import com.trapicheocity.worldgen.city.chunk.StreetChunk;

public final class CityChunkTypes {
    private final CityChunkType street;
    private final CityChunkType mesa;
    private final CityChunkType intersection;

    public CityChunkTypes(CityConfig config) {
        this.street = StreetChunk.create(config);
        this.mesa = MesaChunk.create(config);
        this.intersection = IntersectionChunk.create(config);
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
