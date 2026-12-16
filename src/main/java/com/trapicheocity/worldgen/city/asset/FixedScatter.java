package com.trapicheocity.worldgen.city.asset;

import com.trapicheocity.worldgen.city.ScatterContext;

import java.util.ArrayList;
import java.util.List;

public record FixedScatter(String id, List<AssetPlacement> placements) implements AssetScatter {
    public FixedScatter {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("id required");
        placements = List.copyOf(placements);
    }

    public static FixedScatter of(String id, List<AssetPlacement> placements) {
        return new FixedScatter(id, placements);
    }

    public static Builder builder(String id) {
        return new Builder(id);
    }

    @Override
    public List<AssetPlacement> scatter(ScatterContext ctx) {
        return placements;
    }

    @Override
    public String id() {
        return id;
    }

    public static final class Builder {
        private final String id;
        private final List<AssetPlacement> entries = new ArrayList<>();

        public Builder(String id) {
            this.id = id;
        }

        public Builder add(String assetId, int u, int v, HeightReference reference, int y, Facing facing) {
            entries.add(new AssetPlacement(assetId, u, v, reference, y, facing));
            return this;
        }

        public FixedScatter build() {
            return new FixedScatter(id, entries);
        }
    }
}
