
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

        if (Boolean.getBoolean("trapicheo.tour")) {
            startTour(player, pos);
        }
    }

    /**
     * Solo desarrollo ({@code -Dtrapicheo.tour=true}): recorre la meseta más cercana con puntos de vista fijos
     * (cámara cenital y a pie de calle), uno cada pocos segundos, para sacar capturas de pantalla.
     */
    /** La meseta más cercana cuyas 64x64 columnas son todas de bioma city (sin recortes), o la que contiene el punto. */
    private static com.trapicheocity.worldgen.city.mesa.MesaSite fullCityMesa(ServerLevel level,
            com.trapicheocity.worldgen.city.CityConfig config, BlockPos around) {
        var best = com.trapicheocity.worldgen.city.mesa.MesaSite.containing(config, around.getX(), around.getZ());
        double bestDistance = Double.MAX_VALUE;
        int period = config.periodBlocks();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                var site = com.trapicheocity.worldgen.city.mesa.MesaSite.containing(config,
                        around.getX() + dx * period, around.getZ() + dz * period);
                boolean full = true;
                for (int x = 0; x < site.size() && full; x += 4) {
                    for (int z = 0; z < site.size() && full; z += 4) {
                        full = level.getUncachedNoiseBiome((site.originX() + x) >> 2, config.cityHeight() >> 2,
                                (site.originZ() + z) >> 2).is(ModBiomes.CITY);
                    }
                }
                double distance = Math.hypot(dx, dz);
                if (full && distance < bestDistance) {
                    best = site;
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    private static void startTour(ServerPlayer player, BlockPos around) {
        var config = com.trapicheocity.worldgen.city.CityConfig.defaults();
        var layout = new com.trapicheocity.worldgen.city.CityLayout(config);
        var site = fullCityMesa(player.level(), config, around);
        var plan = com.trapicheocity.worldgen.city.mesa.MesaDistrictStyles.byId(config.mesaStyle()).plan(site,
                com.trapicheocity.worldgen.city.mesa.MesaMask.allCity(layout, site), player.level().getSeed());
        int cx = site.originX() + site.size() / 2;
        int cz = site.originZ() + site.size() / 2;
        int top = config.cityHeight() + config.mesaHeight() + 1; // y de los pies sobre la superficie de la meseta
        java.util.List<double[]> views = new java.util.ArrayList<>();
        // x, y, z, yaw, pitch ; yaw 0 = mira al sur, 180 = norte, -90 = este, 90 = oeste
        views.add(new double[]{cx + 0.5, top + 110, cz + 0.5, 0, 90});
        // patio interior de la manzana noroeste (de pie en el centro, mirando a este y a oeste)
        views.add(new double[]{site.originX() + 17.0, top + 12, site.originZ() + 11.5, 0, 55});
        views.add(new double[]{site.originX() + 17.5, top + 1, site.originZ() + 17.5, -90, 8});
        views.add(new double[]{site.originX() + 17.5, top + 1, site.originZ() + 17.5, 90, 8});
        views.add(new double[]{site.originX() + 31.5, top + 1, site.originZ() + 2.5, 0, 3});
        views.add(new double[]{site.originX() + 2.5, top + 1, site.originZ() + 31.5, -90, 3});
        views.add(new double[]{site.originX() + 31.5, top + 25, site.originZ() + 12.5, 0, 35});
        int shown = 0;
        for (var piece : plan.pieces()) {
            if (!piece.spec().kind().equals("building") || shown++ % 3 != 1 || views.size() >= 14) {
                continue;
            }
            var spec = piece.spec();
            int fx = site.originX() + piece.localX(spec.frontX(), spec.d() - 1);
            int fz = site.originZ() + piece.localZ(spec.frontX(), spec.d() - 1);
            var out = piece.frontSide();
            // delante de la puerta, a 3 bloques (la avenida es estrecha: más lejos caería dentro del edificio de enfrente), mirando a la fachada (yaw 0 mira al sur, +z)
            float yaw = switch (out) { case NORTH -> 0; case SOUTH -> 180; case EAST -> 90; default -> -90; };
            views.add(new double[]{fx + 0.5 + out.dx() * 3, top + 2.5, fz + 0.5 + out.dz() * 3, yaw, 12});
        }
        var server = player.level().getServer();
        int[] step = {0};
        java.util.concurrent.atomic.AtomicInteger ticks = new java.util.concurrent.atomic.AtomicInteger();
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (ticks.incrementAndGet() % 160 != 0) {
                return;
            }
            // la segunda vuelta es de noche, para ver la iluminación
            if (step[0] == views.size()) {
                s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "time set midnight");
            }
            double[] v = views.get(step[0] % views.size());
            step[0]++;
            player.teleportTo(player.level(), v[0], v[1], v[2], Set.of(), (float) v[3], (float) v[4], true);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
    }
}
