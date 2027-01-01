package com.trapicheocity.worldgen;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Ajustes de worldgen del bioma ciudad, en {@code config/trapicheocity.json}. Se leen antes de registrar la región de
 * TerraBlender (los rangos de clima no se pueden cambiar después). Sin dependencias de Minecraft para poder probarlos con JUnit.
 *
 * @param biomeExtent  1..5: cuánto se ensanchan los rangos de clima del bioma (1 = el antiguo, estrecho)
 * @param regionWeight 1..10: peso de la región en TerraBlender (frecuencia)
 */
public record CityBiomeSettings(int biomeExtent, int regionWeight) {
	public static final String FILE_NAME = "trapicheocity.json";
	public static final int DEFAULT_EXTENT = 3;
	public static final int MAX_EXTENT = 5;
	public static final int DEFAULT_WEIGHT = 4;
	public static final int MAX_WEIGHT = 10;
	/** Versión del archivo: sin ella (archivos antiguos) 1 / 2 eran los valores por defecto de antes y se pasan a los nuevos. */
	public static final int FILE_VERSION = 2;
	private static final int LEGACY_EXTENT = 1;
	private static final int LEGACY_WEIGHT = 2;

	private static final Logger LOGGER = LoggerFactory.getLogger("trapicheocity");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public CityBiomeSettings {
		biomeExtent = Math.max(1, Math.min(MAX_EXTENT, biomeExtent));
		regionWeight = Math.max(1, Math.min(MAX_WEIGHT, regionWeight));
	}

	public static CityBiomeSettings defaults() {
		return new CityBiomeSettings(DEFAULT_EXTENT, DEFAULT_WEIGHT);
	}

	/** Rangos de clima del bioma, por nombre de constante de {@code ParameterUtils} (índices de erosión 0..6). */
	public record Ranges(int erosionMin, int erosionMax, String continentalnessMin, String continentalnessMax,
						 String weirdnessMin, String weirdnessMax) {
	}

	/** Rangos del nivel de extensión indicado (se acota a 1..5). El nivel 1 es exactamente el original (el de antes de la versión 2). */
	public static Ranges rangesFor(int extent) {
		int level = Math.max(1, Math.min(MAX_EXTENT, extent));
		return switch (level) {
			case 1 -> new Ranges(2, 2, "MID_INLAND", "FAR_INLAND", "MID_SLICE_NORMAL_ASCENDING", "MID_SLICE_NORMAL_DESCENDING");
			case 2 -> new Ranges(1, 3, "MID_INLAND", "FAR_INLAND", "MID_SLICE_NORMAL_ASCENDING", "MID_SLICE_NORMAL_DESCENDING");
			case 3 -> new Ranges(1, 3, "NEAR_INLAND", "FAR_INLAND", "MID_SLICE_NORMAL_ASCENDING", "LOW_SLICE_NORMAL_DESCENDING");
			case 4 -> new Ranges(1, 4, "NEAR_INLAND", "FAR_INLAND", "MID_SLICE_NORMAL_ASCENDING", "LOW_SLICE_VARIANT_ASCENDING");
			default -> new Ranges(1, 4, "NEAR_INLAND", "FAR_INLAND", "MID_SLICE_NORMAL_ASCENDING", "MID_SLICE_VARIANT_DESCENDING");
		};
	}

	/** Lee el JSON; si falta o está roto una clave, usa su valor por defecto; los valores se acotan. */
	public static CityBiomeSettings parse(String json) {
		int extent = DEFAULT_EXTENT;
		int weight = DEFAULT_WEIGHT;
		try {
			JsonElement root = JsonParser.parseString(json);
			if (root.isJsonObject()) {
				JsonObject o = root.getAsJsonObject();
				extent = readInt(o, "biome_extent", extent);
				weight = readInt(o, "region_weight", weight);
				if (!o.has("settings_version") && extent == LEGACY_EXTENT && weight == LEGACY_WEIGHT) {
					return defaults(); // el archivo creado con los valores antiguos: ahora el bioma es grande por defecto
				}
			}
		} catch (RuntimeException e) {
			LOGGER.warn("trapicheocity.json no es JSON válido, uso los valores por defecto: {}", e.getMessage());
		}
		return new CityBiomeSettings(extent, weight);
	}

	private static int readInt(JsonObject o, String key, int fallback) {
		JsonElement e = o.get(key);
		if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) return fallback;
		double d = e.getAsDouble();
		return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, Math.round(d)));
	}

	public String toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("_ayuda", "biome_extent 1..5: tamaño de las zonas de ciudad (1 = estrecho, 3 = como un bioma normal, 5 = las mayores). region_weight 1..10: frecuencia (4 = normal). Solo afecta a chunks NUEVOS.");
		o.addProperty("settings_version", FILE_VERSION);
		o.addProperty("biome_extent", biomeExtent);
		o.addProperty("region_weight", regionWeight);
		return GSON.toJson(o);
	}

	/** Lee {@code path}; si no existe lo crea con los valores por defecto. Nunca lanza. */
	public static CityBiomeSettings loadOrCreate(Path path) {
		try {
			if (Files.isRegularFile(path)) {
				String text = Files.readString(path, StandardCharsets.UTF_8);
				CityBiomeSettings s = parse(text);
				if (!text.contains("settings_version")) Files.writeString(path, s.toJson(), StandardCharsets.UTF_8);
				LOGGER.info("Bioma ciudad: biome_extent={}, region_weight={}", s.biomeExtent, s.regionWeight);
				return s;
			}
			CityBiomeSettings d = defaults();
			Files.createDirectories(path.getParent());
			Files.writeString(path, d.toJson(), StandardCharsets.UTF_8);
			return d;
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("No se pudo leer/crear {}: {}", path, e.getMessage());
			return defaults();
		}
	}

	public static CityBiomeSettings load() {
		return loadOrCreate(FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME));
	}
}
