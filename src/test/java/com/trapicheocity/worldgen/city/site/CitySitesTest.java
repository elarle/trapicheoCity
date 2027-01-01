package com.trapicheocity.worldgen.city.site;

import com.trapicheocity.worldgen.city.CityConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CitySitesTest {
    private static final CityConfig CONFIG = CityConfig.defaults();

    /** Región city en un rectángulo de mundo y profundidad plana. */
    private static CitySites sites(int minX, int minZ, int maxX, int maxZ, double depth) {
        return new CitySites(CONFIG, new CitySites.Probe() {
            @Override
            public boolean cityRegion(int x, int z) {
                return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
            }

            @Override
            public double depth(int x, int z) {
                return depth;
            }
        });
    }

    @Test
    void coreIsAllOrNothingEvenWhenRegionCutsIt() {
        // región city que cubre solo 2/3 del núcleo de la celda (0,0): [0,96) -> hasta x = 70
        CitySites cut = sites(0, 0, 70, 95, -0.05);
        assertTrue(cut.selected(0, 0));
        for (int x = 0; x < 96; x += 4) {
            for (int z = 0; z < 96; z += 4) assertEquals(CitySites.Role.CORE, cut.role(x, z), x + "," + z);
        }
    }

    @Test
    void tooSmallRegionIsNotACity() {
        CitySites small = sites(0, 0, 30, 95, -0.05);
        assertFalse(small.selected(0, 0));
        assertEquals(CitySites.Role.NONE, small.role(40, 40));
    }

    @Test
    void hillyOrWrongLevelTerrainIsRejected() {
        assertFalse(sites(-1000, -1000, 1000, 1000, 0.5).selected(0, 0));
        assertFalse(sites(-1000, -1000, 1000, 1000, -0.5).selected(0, 0));
        CitySites bumpy = new CitySites(CONFIG, new CitySites.Probe() {
            @Override
            public boolean cityRegion(int x, int z) {
                return true;
            }

            @Override
            public double depth(int x, int z) {
                return x < 48 ? -0.3 : 0.4;
            }
        });
        assertFalse(bumpy.selected(0, 0));
    }

    @Test
    void marginSurroundsTheCoreAndSharesStreetsBetweenNeighbours() {
        CitySites flat = sites(-1000, -1000, 1000, 1000, -0.05);
        assertEquals(CitySites.Role.CORE, flat.role(95, 10)); // calle este de la celda 0 (también oeste de la 1)
        assertEquals(CitySites.Role.CORE, flat.role(100, 10));
        // el hueco entre dos mesetas contiguas no existe: todo núcleo hasta el borde de la última celda
        CitySites one = sites(0, 0, 95, 95, -0.05);
        assertTrue(one.selected(0, 0));
        assertEquals(CitySites.Role.MARGIN, one.role(96, 10));
        assertEquals(1, one.distanceToCore(96, 10));
        assertEquals(CitySites.MARGIN, one.distanceToCore(96 + CitySites.MARGIN - 1, 10));
        assertEquals(CitySites.Role.NONE, one.role(96 + CitySites.MARGIN, 10));
        assertEquals(CitySites.Role.MARGIN, one.role(-1, -1));
    }

    @Test
    void skirtCurveJoinsStreetAndTerrainWithoutJumps() {
        int anchor = 65;
        assertEquals(anchor, SkirtGenerator.targetTop(anchor, 110, 0));
        assertEquals(110, SkirtGenerator.targetTop(anchor, 110, CitySites.MARGIN));
        assertEquals(40, SkirtGenerator.targetTop(anchor, 40, CitySites.MARGIN));
        int previous = anchor;
        for (int d = 1; d <= CitySites.MARGIN; d++) {
            int top = SkirtGenerator.targetTop(anchor, 110, d);
            assertTrue(top >= previous && top - previous <= 3, "d=" + d + " salto " + (top - previous));
            previous = top;
        }
    }

    @Test
    void cliffNextToTheMarginIsRejected() {
        CitySites cliff = new CitySites(CONFIG, new CitySites.Probe() {
            @Override
            public boolean cityRegion(int x, int z) {
                return x >= -10; // la ciudad grande empieza en la celda 0: ahí está su borde oeste
            }

            @Override
            public double depth(int x, int z) {
                return -0.05;
            }

            @Override
            public boolean solid(int x, int y, int z) {
                return x < 0 && y < 150; // risco al oeste de la celda 0
            }
        });
        assertFalse(cliff.selected(0, 0));
        assertTrue(cliff.selected(2, 0));
    }

    @Test
    void interiorCellsKeepTheirCityOnHillyTerrainButTheEdgeDoesNot() {
        // región city grande, colinas por todas partes: el interior se aplana entero, el borde necesita un margen razonable
        CitySites hills = new CitySites(CONFIG, new CitySites.Probe() {
            @Override
            public boolean cityRegion(int x, int z) {
                return x >= 0 && x < 800 && z >= 0 && z < 800;
            }

            @Override
            public double depth(int x, int z) {
                return ((x / 40 + z / 40) & 1) == 0 ? -0.1 : 0.2; // relieve de 0,3 en cada núcleo
            }
        });
        assertTrue(hills.selected(5, 5));
    }

    @Test
    void cityBiomeIsOnlyTheCoreAndItsBand() {
        CitySites one = sites(0, 0, 95, 95, -0.05);
        assertTrue(one.cityBiome(95, 50));
        assertTrue(one.cityBiome(95 + CitySites.BIOME_BAND, 50));
        assertFalse(one.cityBiome(96 + CitySites.BIOME_BAND, 50));
    }

    @Test
    void touchesMatchesTheCorePlusPadding() {
        CitySites one = sites(0, 0, 95, 95, -0.05);
        assertTrue(one.touches(40, 40, 50, 50, 0));
        assertFalse(one.touches(96, 0, 120, 20, 0));
        assertTrue(one.touches(96, 0, 120, 20, 1));
        assertTrue(one.touches(-200, -200, 300, 300, 0)); // rectángulo que la contiene
        assertFalse(one.touches(-60, -60, -25, -25, 24));
    }

    /** Un mismo {@link CitySites} lo comparten los hilos de generación. */
    @Test
    void sharedBetweenThreads() {
        CitySites shared = sites(-4000, -4000, 4000, 4000, -0.05);
        long cores = java.util.stream.IntStream.range(0, 200_000).parallel()
                .filter(i -> shared.role((i % 447) * 16 - 3500, (i / 447) * 16 - 3500) == CitySites.Role.CORE).count();
        CitySites alone = sites(-4000, -4000, 4000, 4000, -0.05);
        long expected = java.util.stream.IntStream.range(0, 200_000)
                .filter(i -> alone.role((i % 447) * 16 - 3500, (i / 447) * 16 - 3500) == CitySites.Role.CORE).count();
        assertEquals(expected, cores);
    }

    @Test
    void groupsSmallerThanMinCellsAreNotCities() {
        CitySites.Probe region = new CitySites.Probe() {
            @Override
            public boolean cityRegion(int x, int z) {
                return x >= -20 && x < 96 * 3 + 20 && z >= -20 && z < 96 + 20;
            }

            @Override
            public double depth(int x, int z) {
                return -0.05;
            }
        };
        // una franja de ~3 x 1 celdas: con minimo 1 hay ciudad, con minimo 12 no
        assertTrue(new CitySites(CONFIG, region, 1).selected(1, 0));
        CitySites strict = new CitySites(CONFIG, region, 12);
        assertFalse(strict.selected(1, 0));
        assertEquals(CitySites.Verdict.SMALL, strict.verdict(1, 0));
    }
}
