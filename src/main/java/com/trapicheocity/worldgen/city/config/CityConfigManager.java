package com.trapicheocity.worldgen.city.config;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Server is authoritative. A volatile snapshot is exposed for worldgen/clients.
 * On dedicated servers this is per-process; on integrated servers it's the active world.
 */
public final class CityConfigManager {
    private static final AtomicReference<CityEditorConfig> SNAPSHOT = new AtomicReference<>(CityEditorConfig.defaults());

    private CityConfigManager() {}

    public static CityEditorConfig snapshot() {
        return SNAPSHOT.get();
    }

    public static void setSnapshot(CityEditorConfig config) {
        SNAPSHOT.set(config == null ? CityEditorConfig.defaults() : config);
    }

    public static CityEditorConfig get(ServerLevel level) {
        CityEditorConfig config = CityWorldConfigSavedData.get(level).config();
        setSnapshot(config);
        return config;
    }

    public static CityEditorConfig get(MinecraftServer server) {
        return get(Objects.requireNonNull(server.overworld(), "overworld"));
    }

    public static CityEditorConfig update(ServerLevel level, java.util.function.UnaryOperator<CityEditorConfig> updater) {
        CityWorldConfigSavedData data = CityWorldConfigSavedData.get(level);
        data.update(updater);
        CityEditorConfig next = data.config();
        setSnapshot(next);
        return next;
    }
}
