package com.trapicheocity.worldgen.city.mesa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trapicheocity.worldgen.city.CityConfig;
import com.trapicheocity.worldgen.city.CityLayout;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Ciudad por bloques: puertas a la calle, edificios pegados, sin cortes entre chunks, luz y plano completo. */
class CityBlocksStyleTest {
    private static final CityConfig CONFIG = CityConfig.defaults();
    private static final CityLayout LAYOUT = new CityLayout(CONFIG);
    private static final MesaDistrictStyle STYLE = MesaDistrictStyles.byId(MesaDistrictStyles.CITY_BLOCKS);

    private static MesaSite site(int ix, int iz) {
        return MesaSite.containing(CONFIG, ix * CONFIG.periodBlocks() + 40, iz * CONFIG.periodBlocks() + 40);
    }

    private static List<MesaPlan> plans() {
        List<MesaPlan> plans = new ArrayList<>();
        for (long seed = 1; seed <= 40; seed++) {
            for (int[] idx : new int[][]{{0, 0}, {-1, -1}, {3, -2}, {-7, 5}}) {
                MesaSite site = site(idx[0], idx[1]);
                plans.add(STYLE.plan(site, MesaMask.allCity(LAYOUT, site), seed * 7919));
            }
        }
        return plans;
    }

    private static boolean building(PlacedPiece p) {
        return p.spec().kind().equals("building");
    }

    @Test
    void planIsValidForManySeeds() {
        for (MesaPlan plan : plans()) {
            MesaMask mask = MesaMask.allCity(LAYOUT, plan.site());
            List<String> errors = MesaPlanChecks.check(plan, mask);
            assertTrue(errors.isEmpty(), errors.toString());
            assertTrue(plan.pieces().stream().filter(CityBlocksStyleTest::building).count() >= 16, "pocos edificios");
        }
    }

    @Test
    void everyDoorFacesTheStreetItIsNextTo() {
        for (MesaPlan plan : plans()) {
            for (PlacedPiece p : plan.pieces()) {
                if (!building(p)) {
                    continue;
                }
                PieceSpec s = p.spec();
                int fx = p.localX(s.frontX(), s.d() - 1);
                int fz = p.localZ(s.frontX(), s.d() - 1);
                Side out = p.frontSide();
                int ox = fx + out.dx();
                int oz = fz + out.dz();
                assertEquals(Zone.ROAD, plan.zone(ox, oz), "delante de la puerta hay calle " + s.id());
                assertEquals(Ground.SIDEWALK, plan.ground(ox, oz), "delante de la puerta hay acera");
                assertEquals(Zone.BUILDING, plan.zone(fx, fz));
            }
        }
    }

    @Test
    void everyBlockIsAClosedRingOfFlushBuildingsAroundAnInnerCourtyard() {
        for (MesaPlan plan : plans()) {
            for (int bx : new int[]{4, 34}) {
                for (int bz : new int[]{4, 34}) {
                    // el anillo (26x26 menos el patio 8x8) está entero cubierto por edificios, sin huecos
                    for (int x = bx; x < bx + 26; x++) {
                        for (int z = bz; z < bz + 26; z++) {
                            boolean court = x >= bx + 9 && x < bx + 17 && z >= bz + 9 && z < bz + 17;
                            Zone zone = plan.zone(x, z);
                            if (court) {
                                assertTrue(zone == Zone.PATIO || zone == Zone.BUILDING, "patio " + zone + " en " + x + "," + z);
                            } else {
                                assertEquals(Zone.BUILDING, zone, "anillo en " + x + "," + z);
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    void courtyardsAreOnlyReachableThroughABuildingPortalWithAGardenDoorAndHoldVillagers() {
        for (MesaPlan plan : plans()) {
            MesaMask mask = MesaMask.allCity(LAYOUT, plan.site());
            boolean[][] reach = MesaPlanChecks.reachable(plan, mask);
            for (int x = 0; x < plan.site().size(); x++) {
                for (int z = 0; z < plan.site().size(); z++) {
                    if (plan.zone(x, z) == Zone.PATIO) {
                        assertTrue(!reach[x][z], "el patio no se alcanza desde la calle sin pasar por un portal " + x + "," + z);
                    }
                }
            }
            long portals = plan.pieces().stream().filter(p -> p.spec().id().endsWith("_patio")).count();
            assertTrue(portals >= 8, "portales al patio: " + portals);
            long inCourts = plan.villagers().stream().filter(v -> v.pieceId().equals("patio")).count();
            assertEquals(12, inCourts, "tres aldeanos en cada uno de los cuatro patios");
        }
    }

    @Test
    void everyMesaHasOneWeaponsShopWithItsWeaponsmithAndNeighbourhoodShops() {
        for (MesaPlan plan : plans()) {
            long weapons = plan.pieces().stream().filter(p -> p.spec().id().startsWith("shop_weapons")).count();
            assertEquals(1, weapons, "una armería por meseta");
            assertEquals("trapicheo:gunsmith|minecraft:weaponsmith", STYLE.professionOf("shop_weapons_w8_f3_brick"));
            assertTrue(plan.pieces().stream().filter(p -> p.spec().id().startsWith("shop_")).count() >= 5, "comercios de barrio");
        }
    }

    @Test
    void everyFloorCanHaveANeighbourAndGroundFloorsHaveKeepersOrResidents() {
        int upper = 0;
        for (MesaPlan plan : plans()) {
            upper += plan.villagers().stream().filter(v -> v.dy() > 0).count();
            for (MesaPlan.VillagerSpawn v : plan.villagers()) {
                assertTrue(v.dy() % 4 == 0, "los pisos son de 4 de alto: " + v);
            }
        }
        assertTrue(upper > plans().size() * 10, "vecinos en pisos: " + upper);
    }

    @Test
    void rowsNeverCrossAChunkInTheirDepthSoBedsStairsAndDoorsAreNotCut() {
        for (MesaPlan plan : plans()) {
            for (PlacedPiece p : plan.pieces()) {
                if (building(p)) {
                    // la profundidad del edificio (donde van camas, escaleras y puertas) cae dentro de un solo chunk
                    boolean alongZ = p.frontSide() == Side.NORTH || p.frontSide() == Side.SOUTH;
                    int lo = alongZ ? p.minZ() : p.minX();
                    int hi = alongZ ? p.maxZ() : p.maxX();
                    assertEquals(lo / 16, hi / 16, "fondo en un solo chunk: " + p);
                    assertTrue(p.spec().beds() >= 1, "sin camas: " + p.spec().id());
                }
            }
        }
    }

    @Test
    void streetLampsGiveLightEveryFewBlocksAndNeverBlockADoor() {
        for (MesaPlan plan : plans()) {
            List<PlacedPiece> lamps = plan.pieces().stream().filter(p -> p.spec().id().equals("street_lamp")).toList();
            assertTrue(lamps.size() >= 24, "farolas: " + lamps.size());
            for (PlacedPiece lamp : lamps) {
                for (PlacedPiece p : plan.pieces()) {
                    if (building(p)) {
                        int fx = p.localX(p.spec().frontX(), p.spec().d() - 1);
                        int fz = p.localZ(p.spec().frontX(), p.spec().d() - 1);
                        assertTrue(Math.abs(fx - lamp.minX()) > 1 || Math.abs(fz - lamp.minZ()) > 1, "farola delante de puerta");
                    }
                }
            }
        }
    }

    @Test
    void printPlan() {
        MesaSite site = site(0, 0);
        MesaPlan plan = STYLE.plan(site, MesaMask.allCity(LAYOUT, site), 12345);
        int n = site.size();
        char[][] g = new char[n][n];
        for (int x = 0; x < n; x++) {
            for (int z = 0; z < n; z++) {
                g[x][z] = switch (plan.zone(x, z)) {
                    case UNUSABLE -> '#'; case RIM -> '|'; case PLAZA -> '+'; case PATH -> ','; case YARD -> ' ';
                    case BUILDING -> 'b'; case PATIO -> '_';
                    case ROAD -> plan.ground(x, z) == Ground.ASPHALT ? ':' : plan.ground(x, z) == Ground.COBBLESTONE ? '~' : '.';
                };
            }
        }
        for (PlacedPiece p : plan.pieces()) {
            char ch = p.spec().id().equals("street_lamp") ? '*' : !building(p) ? 'o' : p.spec().id().startsWith("shop_") ? 'S' : (char) ('A' + p.spec().w() - 8);
            for (int x = p.minX(); x <= p.maxX(); x++) {
                for (int z = p.minZ(); z <= p.maxZ(); z++) {
                    g[x][z] = ch;
                }
            }
            if (building(p)) {
                int fx = p.localX(p.spec().frontX(), p.spec().d() - 1);
                int fz = p.localZ(p.spec().frontX(), p.spec().d() - 1);
                g[fx][fz] = p.frontSide() == Side.NORTH ? '^' : 'v';
            }
        }
        StringBuilder sb = new StringBuilder("\nCITYPLAN\n");
        for (int z = 0; z < n; z++) {
            for (int x = 0; x < n; x++) {
                sb.append(g[x][z]);
            }
            sb.append('\n');
        }
        System.out.println(sb);
    }
}
