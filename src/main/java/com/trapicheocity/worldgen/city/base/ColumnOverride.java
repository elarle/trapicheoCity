package com.trapicheocity.worldgen.city.base;

import com.trapicheocity.worldgen.city.TerrainContext;

public interface ColumnOverride {
    /** Compute once per column; return null when no override applies. */
    BaseGenerator resolve(TerrainContext ctx, int worldX, int worldZ);
}
