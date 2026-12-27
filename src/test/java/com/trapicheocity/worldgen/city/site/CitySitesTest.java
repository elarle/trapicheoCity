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
        assertFalse(sites(-1000, -1000, 1000, 1000, 0.3).selected(0, 0));
        assertFalse(sites(-1000, -1000, 1000, 1000, -0.3).selected(0, 0));
        CitySites bumpy = new CitySites(CONFIG, new CitySites.Probe() {
            @Override
            public boolean cityRegion(int x, int z) {
                return true;
            }

            @Override
            public double depth(int x, int z) {
                return x < 48 ? -0.1 : 0.0;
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
}
