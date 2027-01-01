package com.trapicheocity.worldgen.city.config;

import com.mojang.serialization.Codec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.util.datafix.DataFixTypes;

import java.util.concurrent.atomic.AtomicReference;

public final class CityWorldConfigSavedData extends SavedData {
    public static final String DATA_NAME = "trapicheocity_city_config";
    public static final net.minecraft.resources.Identifier DATA_ID = net.minecraft.resources.Identifier.fromNamespaceAndPath("trapicheocity", DATA_NAME);
    public static final Codec<CityWorldConfigSavedData> CODEC = CityEditorConfig.CODEC.xmap(CityWorldConfigSavedData::new, CityWorldConfigSavedData::config);
    public static final SavedDataType<CityWorldConfigSavedData> TYPE =
            new SavedDataType<>(DATA_ID, CityWorldConfigSavedData::defaults, CODEC, DataFixTypes.LEVEL);

    private final AtomicReference<CityEditorConfig> config;

    public CityWorldConfigSavedData(CityEditorConfig config) {
        this.config = new AtomicReference<>(config == null ? CityEditorConfig.defaults() : config);
    }

    public static CityWorldConfigSavedData defaults() {
        return new CityWorldConfigSavedData(CityEditorConfig.defaults());
    }

    public static CityWorldConfigSavedData get(ServerLevel level) {
        ServerLevel overworld = level.getServer().overworld();
        return overworld.getDataStorage().computeIfAbsent(TYPE);
    }

    public CityEditorConfig config() {
        return config.get();
    }

    public void setConfig(CityEditorConfig next) {
        config.set(next == null ? CityEditorConfig.defaults() : next);
        setDirty();
    }

    public void update(java.util.function.UnaryOperator<CityEditorConfig> updater) {
        config.updateAndGet(current -> {
            CityEditorConfig next = updater.apply(current);
            return next == null ? current : next;
        });
        setDirty();
    }
}
