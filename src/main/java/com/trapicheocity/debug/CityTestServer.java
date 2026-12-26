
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

        if (Boolean.getBoolean("trapicheo.pathtest")) {
            CityPathTest.register();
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
        int ox = site.originX();
        int oz = site.originZ();
        int cx = ox + site.size() / 2;
        int cz = oz + site.size() / 2;
        int top = config.cityHeight() + config.mesaHeight() + 1; // y de los pies sobre el suelo de un edificio (73)
        java.util.List<double[]> views = new java.util.ArrayList<>();
        // x, y, z, yaw, pitch ; yaw 0 = mira al sur, 180 = norte, -90 = este, 90 = oeste
        views.add(new double[]{cx + 0.5, top + 110, cz + 0.5, 0, 90});                 // desde arriba
        views.add(new double[]{ox + 32, top + 40, oz - 30, 0, 38});                    // de lejos, por el norte
        views.add(new double[]{ox + 24, top, oz + 2.5, 0, 4});                         // acera norte, fachada del slot (1,0)
        views.add(new double[]{ox + 40, top, oz + 2.5, 0, 4});                         // acera, slot (2,0)
        views.add(new double[]{ox + 56, top, oz + 2.5, 0, 4});                         // acera, slot (3,0) esquina
        views.add(new double[]{ox + 17.5, top, oz + 2.5, -90, 3});                     // a lo largo de la acera
        views.add(new double[]{ox + 24.5, top, oz + 5.5, 0, 22});                      // portal del slot (1,0): llegada, escalera
        views.add(new double[]{ox + 24.5, top + 4, oz + 5.5, 0, 22});                  // primer piso
        views.add(new double[]{ox + 21.5, top, oz + 9.5, 90, 8});                      // vivienda izquierda, planta baja
        views.add(new double[]{ox + 27.5, top, oz + 9.5, -90, 8});                     // vivienda derecha, planta baja
        views.add(new double[]{ox + 21.5, top + 4, oz + 9.5, 90, 8});                  // vivienda izquierda, primer piso
        views.add(new double[]{ox + 27.5, top + 4, oz + 9.5, -90, 8});                 // vivienda derecha, primer piso
        views.add(new double[]{ox + 23.5, top, oz + 12.5, 0, 5});                      // pasaje al patio (puertas dobles), desde el vestibulo
        views.add(new double[]{ox + 23.5, top, oz + 20.5, 180, 5});                    // el mismo pasaje desde el patio
        views.add(new double[]{cx + 0.5, top + 16, cz + 0.5, 0, 62});                  // patio desde arriba
        views.add(new double[]{ox + 36.5, top, oz + 8.5, 90, 8});                      // dentro de la tienda del slot (2,0)
        views.add(new double[]{ox + 25.5, top, oz + 10.5, 90, 20});                    // vestibulo: desde la columna libre mirando el hueco
        views.add(new double[]{ox + 24.5, top + 4, oz + 10.5, 180, 30});               // primer piso: hacia la salida de la escalera
        views.add(new double[]{ox + 25.5, top + 4, oz + 5.5, 0, 35});                  // primer piso: llegada, hacia el hueco
        views.add(new double[]{ox + 8.5, top + 40, oz + 70, 180, 35});                 // fachada sur de lejos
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
