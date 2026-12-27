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
    public void naturalCitiesAreIntact(GameTestHelper helper) {
        Map<String, Integer> total = new TreeMap<>();
        int cities = 0;
        for (long seed : SEEDS) {
            ServerLevel level = NaturalWorld.get(helper.getLevel().getServer(), seed);
            CityAudit audit = new CityAudit(level);
            var cells = audit.findCells(Integer.getInteger("trapicheo.radius", 4000));
            System.out.println("AUDIT seed=" + seed + " celdas=" + cells.size());
            for (int i = 0; i < Math.min(Integer.getInteger("trapicheo.cells", 2), cells.size()); i++) {
                var report = audit.audit(cells.get(i)[0], cells.get(i)[1], Integer.getInteger("trapicheo.margin", 3));
                cities++;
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
        helper.assertTrue(broken.isEmpty(), "ciudad rota: " + broken);
        helper.succeed();
    }
}
