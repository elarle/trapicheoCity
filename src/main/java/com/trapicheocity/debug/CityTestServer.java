
package com.trapicheocity.debug;

import com.trapicheocity.worldgen.ModBiomes;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

import java.util.Set;

public final class CityTestServer implements ModInitializer {

    @Override
    public void onInitialize() {

        if (!FabricLoader.getInstance().isDevelopmentEnvironment()) {
            return;
        }

        if (Boolean.getBoolean("trapicheo.validate")) {
            CityRuntimeValidation.register();
        }

        if (!Boolean.getBoolean("trapicheo.autotest")) {
            return;
        }

        ServerPlayConnectionEvents.JOIN.register(
                (handler, sender, server) -> {

                    ServerPlayer player = handler.player;

                    server.execute(() -> teleportToCity(player));
                }
        );
    }

    private static void teleportToCity(ServerPlayer player) {

        ServerLevel level = player.level();

        player.setGameMode(GameType.CREATIVE);

        var result = level.findClosestBiome3d(
                biome -> biome.is(ModBiomes.CITY),
                player.blockPosition(),
                10000,
                32,
                64
        );

        if (result == null) {
            player.sendSystemMessage(
                    Component.literal("CITY biome not found!")
            );
            return;
        }

        BlockPos pos = result.getFirst();

        player.teleportTo(
                level,
                pos.getX() + 0.5,
                100.0,
                pos.getZ() + 0.5,
                Set.of(),
                0.0F,
                45.0F,
                true
        );

        player.sendSystemMessage(
                Component.literal("Welcome to TrapicheoCity!")
        );
    }
}
