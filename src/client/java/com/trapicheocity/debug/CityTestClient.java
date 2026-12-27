
package com.trapicheocity.debug;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

public final class CityTestClient implements ClientModInitializer {

    private static boolean started = false;

    @Override
    public void onInitializeClient() {

        if (!FabricLoader.getInstance().isDevelopmentEnvironment()
                || !Boolean.getBoolean("trapicheo.autotest")) {
            return;
        }

        ScreenEvents.AFTER_INIT.register(
                (client, screen, width, height) -> {

                    if (started || !(screen instanceof TitleScreen)) {
                        return;
                    }

                    started = true;

                    client.execute(() -> {

                        String worldName =
                                "CityTest-" + System.currentTimeMillis();

                        LevelSettings settings = new LevelSettings(
                                worldName,
                                GameType.CREATIVE,
                                LevelSettings.DifficultySettings.DEFAULT,
                                true,
                                WorldDataConfiguration.DEFAULT
                        );

                        WorldOptions options = new WorldOptions(
                                Long.getLong("trapicheo.seed", 123456789L),
                                true,
                                false
                        );

                        client.createWorldOpenFlows().createFreshLevel(
                                worldName,
                                settings,
                                options,
                                WorldPresets::createNormalWorldDimensions,
                                screen
                        );
                    });
                }
        );
    }
}
