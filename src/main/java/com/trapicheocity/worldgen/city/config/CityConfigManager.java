package com.trapicheocity.worldgen.city.config;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.Objects;
import java.util.Optional;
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

    public static synchronized CityEditorConfig get(ServerLevel level) {
        CityEditorConfig config = loadGlobalOrSeed(level);
        CityEditorConfig merged = StructureDiscovery.merge(level, config);
        if (merged != config) {
            GlobalCityConfig.write(merged);
            config = merged;
        }
        setSnapshot(config);
        return config;
    }

    public static synchronized CityEditorConfig get(MinecraftServer server) {
        return get(Objects.requireNonNull(server.overworld(), "overworld"));
    }

    public static synchronized CityEditorConfig update(ServerLevel level, java.util.function.UnaryOperator<CityEditorConfig> updater) {
        CityEditorConfig current = StructureDiscovery.merge(level, loadGlobalOrSeed(level));
        CityEditorConfig next = updater.apply(current);
        if (next == null) next = current;
        next = StructureDiscovery.merge(level, next);
        GlobalCityConfig.write(next);
        setSnapshot(next);
        return next;
    }

    private static CityEditorConfig loadGlobalOrSeed(ServerLevel level) {
        Optional<CityEditorConfig> global = GlobalCityConfig.read();
        if (global.isPresent()) {
            CityEditorConfig current = CityConfigMigrations.migrate(global.get());
            if (current != global.get()) GlobalCityConfig.write(current);
            return current;
        }
        // First run with an existing world: migrate its per-world config into the global file.
        CityEditorConfig seed = CityConfigMigrations.migrate(CityWorldConfigSavedData.get(level).config());
        GlobalCityConfig.write(seed);
        return seed;
    }
}
