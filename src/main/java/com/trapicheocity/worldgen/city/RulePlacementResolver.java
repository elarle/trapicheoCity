package com.trapicheocity.worldgen.city;

import com.trapicheocity.worldgen.city.asset.AssetPlacement;
import com.trapicheocity.worldgen.city.asset.ScatterRandom;
import com.trapicheocity.worldgen.city.config.ChunkTypeId;
import com.trapicheocity.worldgen.city.config.PlacementRule;
import com.trapicheocity.worldgen.city.config.RuleMode;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/** Deterministic per-chunk placement math shared by world generation and the editor preview. */
public final class RulePlacementResolver {
    private RulePlacementResolver() {}

    public static List<AssetPlacement> resolveChunk(
            PlacementRule rule,
            CityConfig cityConfig,
            long worldSeed,
            int chunkX,
            int chunkZ,
            ChunkTypeId chunkType
    ) {
        if (!rule.enabled() || rule.chunkType() != chunkType) return List.of();

        if (rule.mode() == RuleMode.FIXED) {
            return List.of(new AssetPlacement(rule.structureId(), rule.u(), rule.v(),
                    rule.heightReference(), rule.yOffset(), rule.facing()));
        }
        if (rule.mode() == RuleMode.BUILDING_MESA) {
            return List.of();
        }

        // RANDOM street/intersection scatter.
        List<int[]> candidates = new ArrayList<>();
        int sidewalkWidth = cityConfig.aceraWidth();
        for (int u = 0; u < 16; u++) {
            for (int v = 0; v < 16; v++) {
                if (rule.zone().allows(v, sidewalkWidth)) {
                    candidates.add(new int[]{u, v});
                }
            }
        }
        if (candidates.isEmpty()) return List.of();

        long seed = ScatterRandom.scatterSeed(worldSeed, chunkX, chunkZ, rule.id().hashCode());
        SplittableRandom rng = new SplittableRandom(ScatterRandom.mix64(seed));
        for (int i = candidates.size() - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            int[] tmp = candidates.get(i);
            candidates.set(i, candidates.get(j));
            candidates.set(j, tmp);
        }
        int min = Math.max(0, rule.minPerChunk());
        int max = Math.max(min, rule.maxPerChunk());
        int count = max <= min ? min : min + rng.nextInt(max - min + 1);
        count = Math.min(count, candidates.size());

        List<AssetPlacement> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int[] uv = candidates.get(i);
            out.add(new AssetPlacement(rule.structureId(), uv[0], uv[1],
                    rule.heightReference(), rule.yOffset(), rule.facing()));
        }
        return out;
    }
}
