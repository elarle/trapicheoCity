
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

        switch (System.getProperty("trapicheo.tour", "false")) {
            case "true" -> startTour(player, pos);
            case "armeria" -> ShopTour.start(player, pos);
            case "tiendas" -> ShopTour.start(player, pos, true);
            case "camello" -> ShopTour.startDealer(player);
            case "bordes" -> play(player, CityEdgeTour.views(level, pos), () -> {});
            default -> { }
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
        views.add(new double[]{ox + 32, top + 3, oz - 11.5, 0, 8});                    // fachada norte desde la calle
        views.add(new double[]{ox - 8, top + 12, oz + 6, 180, 45});                    // cruce de calles
        views.add(new double[]{ox + 12.5, top, oz + 2.5, 90, 25});                     // esquina NO: escalera de la meseta
        views.add(new double[]{ox + 13.5, top, oz + 5.5, 0, 22});                      // portal de la esquina NO
        views.add(new double[]{ox + 23.5, Double.NaN, oz + 5.5, 0, 25});               // azotea del slot (1,0)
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
        views.add(new double[]{ox + 21.5, top + 3, oz - 6, 0, 0});                     // farola de la barandilla (slot (1,0)) de frente
        views.add(new double[]{ox + 24.5, top + 9, oz - 2.5, 60, 50});                 // la misma desde arriba
        views.add(new double[]{ox + 18, top, oz + 2.5, -115, -30});                    // la misma desde la acera, mirando arriba
        views.add(new double[]{ox + 12.5, top + 2, oz + 2.5, -90, 6});                 // la barandilla de la acera en escorzo
        views.add(new double[]{ox - 6, top + 4, oz + 16, -90, 15});                    // esquina NO, tramo oeste: barandilla y farola con suelo debajo
        views.add(new double[]{ox + 1.5, top, oz + 14.5, 180, 15});                    // esquina NO, tramo oeste desde la acera
        views.add(new double[]{ox + 24.5, top - 5, oz - 8, -20, -8});                  // farola de la calle, a pie de calzada
        views.add(new double[]{ox + 20.5, top - 6, oz - 1.5, -90, 2});                 // acera de la calle a lo largo
        views.add(new double[]{ox + 31, top + 3, oz + 31, 135, 5});                    // farola del patio
        views.add(new double[]{ox + 17.5, top + 4, oz + 11.5, -160, 25});              // sofa, cojines y ventana del primer piso
        views.add(new double[]{ox + 19.5, top + 4, oz + 8.5, 180, 10});                // vista por la ventana del frente
        views.add(new double[]{ox + 19.5, top + 4, oz + 12.5, 0, 10});                 // vista por la ventana del patio
        views.add(new double[]{ox + 20.8, top + 4, oz + 5.6, 45, 35});                 // salon del primer piso, izquierda
        views.add(new double[]{ox + 27.5, top + 4, oz + 12.5, -160, 30});               // salon del primer piso, derecha
        views.add(new double[]{ox + 5.5, top + 4, oz + 13.5, -150, 25});               // piso de la esquina
        views.add(new double[]{ox + 16.5, top + 26, oz + 16, -45, 35});                // azoteas y sus farolas
        play(player, views, () -> auditSpawns(player.level(), config, site));
    }

    /** Pasa por los puntos de vista, uno cada 160 ticks; la segunda vuelta es de noche, para ver la iluminación. */
    private static void play(ServerPlayer player, java.util.List<double[]> views, Runnable atNight) {
        int[] step = {0};
        java.util.concurrent.atomic.AtomicInteger ticks = new java.util.concurrent.atomic.AtomicInteger();
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (views.isEmpty() || ticks.incrementAndGet() % 160 != 0) {
                return;
            }
            if (step[0] == views.size()) {
                s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "time set midnight");
            }
            if (step[0] == views.size() + 1) { // ya de noche (farolas encendidas) y con el jugador en el centro
                atNight.run();
            }
            double[] v = views.get(step[0] % views.size());
            step[0]++;
            double y = Double.isNaN(v[1]) ? player.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                    (int) Math.floor(v[0]), (int) Math.floor(v[2])) : v[1];
            player.teleportTo(player.level(), v[0], y, v[2], Set.of(), (float) v[3], (float) v[4], true);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
    }

    /**
     * Cuenta, en la meseta, sus calles y las mesetas vecinas tal como se generaron, las celdas a oscuras donde aparecería
     * un monstruo. Solo mira los chunks enteros de bioma city (en el borde manda el terreno natural).
     */
    private static void auditSpawns(ServerLevel level, com.trapicheocity.worldgen.city.CityConfig config,
            com.trapicheocity.worldgen.city.mesa.MesaSite site) {
        int ground = config.cityHeight() + 1;
        int margin = config.periodBlocks() + 16;
        int chunks = 0;
        int candidates = 0;
        int dark = 0;
        int skipped = 0;
        for (int x = site.originX() - margin; x < site.originX() + site.size() + margin; x += 16) {
            for (int z = site.originZ() - margin; z < site.originZ() + site.size() + margin; z += 16) {
                if (!allCity(level, config, x, z)) continue;
                // Los monstruos solo aparecen en chunks que hacen tick.
                if (!level.shouldTickBlocksAt(new BlockPos(x, ground, z))) {
                    skipped++;
                    continue;
                }
                SpawnAudit.Result result = SpawnAudit.scan(level, new net.minecraft.world.level.levelgen.structure.BoundingBox(
                        x, ground - 1, z, x + 15, ground + 160, z + 15));
                chunks++;
                candidates += result.candidates();
                dark += result.dark().size();
                if (!result.dark().isEmpty()) {
                    com.trapicheocity.TrapicheoCity.LOGGER.warn("[city-audit] chunk {},{}: {} de {} celdas a oscuras, p. ej. {}",
                            (x - site.originX()) >> 4, (z - site.originZ()) >> 4, result.dark().size(), result.candidates(),
                            result.dark().stream().limit(6)
                                    .map(p -> p.offset(-site.originX(), -ground, -site.originZ()).toShortString()).toList());
                }
            }
        }
        var cushions = level.getEntitiesOfClass(net.minecraft.world.entity.decoration.Cushion.class, new net.minecraft.world.phys.AABB(
                site.originX(), ground, site.originZ(), site.originX() + site.size(), ground + 160, site.originZ() + site.size()));
        long places = cushions.stream().map(net.minecraft.world.entity.Entity::position).distinct().count();
        com.trapicheocity.TrapicheoCity.LOGGER.info("[city-audit] cojines en la meseta: {} ({} repetidos, {} sin apoyo)", cushions.size(),
                cushions.size() - places, cushions.stream().filter(c -> !c.survives()).count());
        com.trapicheocity.TrapicheoCity.LOGGER.info("[city-audit] fin: {} chunks ({} sin tick), {} celdas, {} a oscuras",
                chunks, skipped, candidates, dark);
    }

    private static boolean allCity(ServerLevel level, com.trapicheocity.worldgen.city.CityConfig config, int x, int z) {
        for (int dx = 0; dx < 16; dx += 4) {
            for (int dz = 0; dz < 16; dz += 4) {
                if (!level.getUncachedNoiseBiome((x + dx) >> 2, config.cityHeight() >> 2, (z + dz) >> 2).is(ModBiomes.CITY)) {
                    return false;
                }
            }
        }
        return true;
    }
}
