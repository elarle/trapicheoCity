
package com.trapicheocity.debug;

import com.trapicheocity.TrapicheoCity;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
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

        ClientTickEvents.END_CLIENT_TICK.register(CityTestClient::runTourOrder);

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

    /** Órdenes del recorrido de la armería ({@link ShopTour#CLIENT}), una por tick. */
    private static void runTourOrder(Minecraft client) {
        String order = ShopTour.CLIENT.poll();
        if (order == null) {
            return;
        }
        String[] parts = order.split(" ");
        switch (parts[0]) {
            case "slot" -> {
                if (client.player != null) {
                    client.player.getInventory().setSelectedSlot(Integer.parseInt(parts[1]));
                }
            }
            case "fire" -> client.options.keyAttack.setDown(parts[1].equals("on"));
            case "use" -> client.options.keyUse.setDown(parts[1].equals("on"));
            case "log" -> TrapicheoCity.LOGGER.info("[armeria] pantalla del cliente: {}", client.gui.screen());
            case "shot" -> Screenshot.grab(client.gameDirectory, "armeria_" + parts[1] + ".png", client.gameRenderer.mainRenderTarget(), 1, text -> { });
            case "sneak" -> client.options.keyShift.setDown(parts[1].equals("on"));
            case "scroll" -> {
                Screen screen = client.gui.screen();
                if (screen != null) {
                    screen.mouseScrolled(screen.width / 2.0, screen.height / 2.0, 0, -Integer.parseInt(parts[1]));
                }
            }
            case "close" -> {
                if (client.player != null) {
                    client.player.closeContainer();
                }
            }
            default -> { }
        }
    }
}
