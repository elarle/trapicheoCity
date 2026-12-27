package com.trapicheocity.gametest;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.ServerLevelData;
import terrablender.util.LevelUtils;

import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * Un overworld de terreno natural (preset normal, con TerraBlender y los mixins de la ciudad) creado dentro del servidor de
 * GameTests, que de por si solo tiene un mundo plano. Sirve para generar ciudades de verdad sin ventana ni EULA.
 */
final class NaturalWorld {
    private NaturalWorld() {}

    /** Overworld natural con la semilla dada (cada semilla, su dimension y su generador). */
    static synchronized ServerLevel get(MinecraftServer server, long seed) {
        try {
            var registries = server.registryAccess();
            Field settingsField = MinecraftServer.class.getDeclaredField("worldGenSettings");
            settingsField.setAccessible(true);
            WorldGenSettings old = (WorldGenSettings) settingsField.get(server);
            settingsField.set(server, new WorldGenSettings(new WorldOptions(seed, true, false), old.dimensions()));
            var list = registries.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                    .getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD);
            var settings = registries.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
            var type = registries.lookupOrThrow(Registries.DIMENSION_TYPE).getOrThrow(BuiltinDimensionTypes.OVERWORLD);
            var generator = new NoiseBasedChunkGenerator(MultiNoiseBiomeSource.createFromList(
                    // Lista propia: TerraBlender guarda su mapa de regiones dentro de la lista y solo la inicia una vez, así que con la
                    // del preset todas las semillas compartirían las regiones de la primera.
                    new Climate.ParameterList<>(list.value().parameters().values())), settings);
            LevelUtils.initializeBiomes(registries, type, LevelStem.OVERWORLD, generator, seed);
            LevelStem stem = new LevelStem(type, generator);
            Field storage = MinecraftServer.class.getDeclaredField("storageSource");
            storage.setAccessible(true);
            Field exec = MinecraftServer.class.getDeclaredField("executor");
            exec.setAccessible(true);
            ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, Identifier.parse("trapicheocity_test:n" + Long.toString(seed).replace('-', 'm')));
            var data = new DerivedLevelData(server.getWorldData(), (ServerLevelData) server.overworld().getLevelData());
            return new ServerLevel(server, (Executor) exec.get(server), (LevelStorageSource.LevelStorageAccess) storage.get(server),
                    data, key, stem, false, BiomeManager.obfuscateSeed(seed), List.of(), false);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
