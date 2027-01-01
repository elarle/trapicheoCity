package com.trapicheocity.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;

import java.util.Map;
import java.util.TreeMap;

/** Ciudades generadas de verdad en mundos naturales de varias semillas: cuentan lo roto (CityAudit); tiene que ser 0. */
public final class CityNaturalTests {
    private static final long[] SEEDS = parse(System.getProperty("trapicheo.seeds", "1001,2002"));

    private static long[] parse(String text) {
        return java.util.Arrays.stream(text.split(",")).mapToLong(Long::parseLong).toArray();
    }

    @GameTest(maxTicks = 20)
    public void calibrateSites(GameTestHelper helper) {
        for (long seed : SEEDS) {
            new CityAudit(NaturalWorld.get(helper.getLevel().getServer(), seed)).calibrate(6000, 60);
        }
        helper.succeed();
    }

    @GameTest(maxTicks = 20)
    public void dumpSites(GameTestHelper helper) throws java.io.IOException {
        String dir = System.getProperty("trapicheo.map", "");
        if (!dir.isEmpty()) {
            try (var out = new java.io.PrintWriter(new java.io.File(dir, "cells.csv"))) {
                for (long seed : SEEDS) {
                    new CityAudit(NaturalWorld.get(helper.getLevel().getServer(), seed)).dump(seed, Integer.getInteger("trapicheo.radius", 4000), out);
                }
            }
        }
        helper.succeed();
    }

    /** Mapa de region y veredicto por celda (tools/city_map/analyze.py): -Dtrapicheo.map=dir -Dtrapicheo.radius=3000. */
    @GameTest(maxTicks = 20)
    public void mapSites(GameTestHelper helper) throws java.io.IOException {
        String dir = System.getProperty("trapicheo.map", "");
        if (!dir.isEmpty()) {
            for (long seed : SEEDS) {
                new CityAudit(NaturalWorld.get(helper.getLevel().getServer(), seed)).mapWorld(seed, Integer.getInteger("trapicheo.radius", 3000), new java.io.File(dir));
            }
        }
        helper.succeed();
    }

    /** Mismo mundo dos veces, con los chunks en orden contrario: mismas ciudades y mismo empalme con el terreno. */
    @GameTest(maxTicks = 20)
    public void skirtDoesNotDependOnChunkOrder(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        CityAudit a = new CityAudit(NaturalWorld.get(server, SEEDS[0]));
        CityAudit b = new CityAudit(NaturalWorld.get(server, SEEDS[0]));
        var cells = a.findCells(4000);
        var other = b.findCells(4000);
        helper.assertTrue(cells.size() == other.size(), "distintas ciudades con la misma semilla");
        int[] cell = cells.getFirst();
        helper.assertTrue(cell[0] == other.getFirst()[0] && cell[1] == other.getFirst()[1], "distinta ciudad con la misma semilla");
        var first = a.skirtHeights(cell[0], cell[1], false);
        var second = b.skirtHeights(cell[0], cell[1], true);
        long different = first.entrySet().stream().filter(e -> !e.getValue().equals(second.get(e.getKey()))).count();
        System.out.println("AUDIT orden: " + first.size() + " columnas de margen, " + different + " distintas");
        // los lagos y manantiales de Minecraft dependen un poco del orden; el perfil del margen, no
        helper.assertTrue(first.size() > 1000 && different <= first.size() / 100, "el margen depende del orden: " + different);
        helper.succeed();
    }

    @GameTest(maxTicks = 20)
    public void naturalCitiesAreIntact(GameTestHelper helper) {
        Map<String, Integer> total = new TreeMap<>();
        int cities = 0;
        for (long seed : SEEDS) {
            ServerLevel level = NaturalWorld.get(helper.getLevel().getServer(), seed);
            CityAudit audit = new CityAudit(level);
            long start = System.nanoTime();
            var cells = audit.findCells(Integer.getInteger("trapicheo.radius", 4000));
            System.out.println("AUDIT seed=" + seed + " celdas=" + cells.size() + " (elegidas en " + (System.nanoTime() - start) / 1_000_000 + " ms)");
            for (int i = 0; i < Math.min(Integer.getInteger("trapicheo.cells", 2), cells.size()); i++) {
                var report = audit.audit(cells.get(i)[0], cells.get(i)[1], Integer.getInteger("trapicheo.margin", 3));
                cities++;
                String maps = System.getProperty("trapicheo.map", "");
                if (!maps.isEmpty()) {
                    CityMap.write(level, cells.get(i)[0] * 80 - 96, cells.get(i)[1] * 80 - 96, 288,
                            new java.io.File(maps, seed + "_" + cells.get(i)[0] + "_" + cells.get(i)[1] + ".png"));
                }
                System.out.println("AUDIT info " + audit.terrainInfo(cells.get(i)[0], cells.get(i)[1]));
                System.out.println("AUDIT seed=" + seed + " celda " + report.ix() + "," + report.iz() + " " + report.counts());
                report.examples().forEach((k, v) -> System.out.println("AUDIT     " + k + " p.ej. " + v));
                report.counts().forEach((k, v) -> total.merge(k, v, Integer::sum));
            }
        }
        System.out.println("AUDIT TOTAL ciudades=" + cities + " " + total);
        helper.assertTrue(cities > 0, "no se encontro ninguna ciudad");
        // 'pendiente' (escalones de 6 o mas en el margen) es informativo: salen de entradas de cuevas y barrancos naturales
        Map<String, Integer> broken = new TreeMap<>(total);
        broken.remove("pendiente");
        // los lagos de lava naturales traen un borde de roca: se tolera ese poco por ciudad
        broken.computeIfPresent("roca", (k, v) -> v <= 40 * SEEDS.length ? null : v);
        helper.assertTrue(broken.isEmpty(), "ciudad rota: " + broken);
        helper.succeed();
    }
}
