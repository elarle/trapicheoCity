package com.trapicheocity.worldgen.city.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.trapicheocity.TrapicheoCity;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

/**
 * Mod-wide city editor configuration stored in {@code config/trapicheocity-city.json}.
 * Rules saved here are shared by every world instead of being tied to a single save.
 */
public final class GlobalCityConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final String FILE_NAME = "trapicheocity-city.json";

    private GlobalCityConfig() {}

    public static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
    }

    public static Optional<CityEditorConfig> read() {
        Path path = path();
        if (!Files.isRegularFile(path)) return Optional.empty();
        try {
            String json = Files.readString(path, StandardCharsets.UTF_8);
            CityEditorConfig config = CityEditorConfig.CODEC
                    .parse(JsonOps.INSTANCE, JsonParser.parseString(json))
                    .result()
                    .orElse(null);
            if (config == null) {
                TrapicheoCity.LOGGER.warn("Ignoring invalid global city config at {}", path);
                return Optional.empty();
            }
            return Optional.of(config);
        } catch (Exception e) {
            TrapicheoCity.LOGGER.warn("Failed to read global city config {}: {}", path, e.getMessage());
            return Optional.empty();
        }
    }

    public static void write(CityEditorConfig config) {
        Path path = path();
        try {
            Files.createDirectories(path.getParent());
            String json = GSON.toJson(CityEditorConfig.CODEC
                    .encodeStart(JsonOps.INSTANCE, config)
                    .getOrThrow(error -> new IllegalStateException("Could not encode city config: " + error)));
            Path temp = path.resolveSibling(path.getFileName() + ".tmp");
            Files.writeString(temp, json, StandardCharsets.UTF_8);
            try {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            TrapicheoCity.LOGGER.warn("Failed to write global city config {}: {}", path, e.getMessage());
        }
    }
}
