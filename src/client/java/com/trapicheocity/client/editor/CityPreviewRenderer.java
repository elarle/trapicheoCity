package com.trapicheocity.client.editor;

import com.trapicheocity.worldgen.city.ChunkOrientation;
import com.trapicheocity.worldgen.city.CityConfig;
import com.trapicheocity.worldgen.city.CityLayout;
import com.trapicheocity.worldgen.city.asset.HeightReference;
import com.trapicheocity.worldgen.city.config.ChunkTypeId;
import com.trapicheocity.worldgen.city.config.PlacementRule;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.Level;

public final class CityPreviewRenderer {
    private static boolean registered;

    private CityPreviewRenderer() {}

    public static void register() {
        if (registered) return;
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick(client));
    }

    private static void tick(Minecraft client) {
        PlacementRule rule = CityEditorState.previewRule;
        ChunkTypeId type = CityEditorState.previewChunkType;
        Level level = client.level;
        if (rule == null || type == null || level == null || client.player == null) return;
        if (client.player.tickCount % 10 != 0) return; // lightweight

        CityConfig config = CityConfig.defaults();
        CityLayout layout = new CityLayout(config);
        BlockPos p = client.player.blockPosition();
        int pcx = p.getX() >> 4;
        int pcz = p.getZ() >> 4;
        int radius = 6;
        for (int cx = pcx - radius; cx <= pcx + radius; cx++) {
            for (int cz = pcz - radius; cz <= pcz + radius; cz++) {
                ChunkTypeId ct = classify(layout, cx, cz);
                if (ct != type) continue;
                ChunkOrientation o = orientationFor(layout, cx, cz, ct);
                int lx = o.toLocalX(rule.u(), rule.v());
                int lz = o.toLocalZ(rule.u(), rule.v());
                int x = (cx * 16) + lx;
                int z = (cz * 16) + lz;
                int y = resolveY(rule, config, layout, x, z);
                // marker particles at anchor and corners of a small column
                for (int dy = 0; dy < 3; dy++) {
                    level.addParticle(ParticleTypes.END_ROD, x + 0.5, y + dy + 0.1, z + 0.5, 0.0, 0.0, 0.0);
                }
            }
        }
    }

    private static ChunkTypeId classify(CityLayout layout, int cx, int cz) {
        if (layout.chunkEsInterseccion(cx, cz)) return ChunkTypeId.INTERSECTION;
        if (layout.chunkEsCalleX(cx, cz) || layout.chunkEsCalleZ(cx, cz)) return ChunkTypeId.STREET;
        return ChunkTypeId.MESA;
    }

    private static ChunkOrientation orientationFor(CityLayout layout, int cx, int cz, ChunkTypeId type) {
        if (type == ChunkTypeId.STREET) {
            if (layout.chunkEsCalleX(cx, cz)) return ChunkOrientation.EAST;
            if (layout.chunkEsCalleZ(cx, cz)) return ChunkOrientation.SOUTH;
        }
        return ChunkOrientation.EAST;
    }

    private static int resolveY(PlacementRule rule, CityConfig config, CityLayout layout, int worldX, int worldZ) {
        return switch (rule.heightReference()) {
            case ABSOLUTE -> rule.yOffset();
            case CHUNK_BASE -> config.cityHeight() + rule.yOffset();
            case GROUND -> layout.groundFreeY(worldX, worldZ) + rule.yOffset();
        };
    }
}
