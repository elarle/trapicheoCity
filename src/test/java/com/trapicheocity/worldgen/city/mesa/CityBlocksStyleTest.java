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
                assertTrue(out == Side.NORTH || out == Side.SOUTH, "la puerta mira a una calle con edificios enfrente: " + out);
                int ox = fx + out.dx();
                int oz = fz + out.dz();
                assertEquals(Zone.ROAD, plan.zone(ox, oz), "delante de la puerta hay calle");
                assertEquals(Ground.SIDEWALK, plan.ground(ox, oz), "delante de la puerta hay acera");
                assertEquals(Zone.BUILDING, plan.zone(fx, fz));
                // la fila del portal toca la acera: la fachada no se aleja de la calle
                assertTrue(plan.zone(fx - out.dx() * 0, fz) == Zone.BUILDING);
            }
        }
    }

    @Test
    void buildingsAreFlushInRowsAndOnlyAlleysSeparateThem() {
        for (MesaPlan plan : plans()) {
            for (PlacedPiece p : plan.pieces()) {
                if (!building(p)) {
                    continue;
                }
                // a cada lado (este/oeste): otro edificio pegado, un callejón de 2 o 4 de adoquín entre edificios o la calle
                for (int dx : new int[]{-1, 1}) {
                    int nx = dx < 0 ? p.minX() - 1 : p.maxX() + 1;
                    int z = (p.minZ() + p.maxZ()) / 2;
                    Zone zone = plan.zone(nx, z);
                    assertTrue(zone == Zone.BUILDING || zone == Zone.ROAD, "vecino " + zone);
                    if (zone == Zone.ROAD && plan.ground(nx, z) == Ground.COBBLESTONE) {
                        int width = 0;
                        int at = nx;
                        while (plan.zone(at, z) == Zone.ROAD && plan.ground(at, z) == Ground.COBBLESTONE) {
                            width++;
                            at += dx;
                        }
                        assertTrue((width == 2 || width == 4) && plan.zone(at, z) == Zone.BUILDING,
                                "callejón de 2 o 4 entre edificios en " + nx + "," + z + " ancho " + width);
                    }
                }
            }
        }
    }

    @Test
    void everyBlockHasAPatioReachableThroughAlleysWithoutEnteringBuildings() {
        for (MesaPlan plan : plans()) {
            MesaMask mask = MesaMask.allCity(LAYOUT, plan.site());
            boolean[][] reach = MesaPlanChecks.reachable(plan, mask);
            int patios = 0;
            for (int x = 0; x < plan.site().size(); x++) {
                for (int z = 0; z < plan.site().size(); z++) {
                    if (plan.zone(x, z) == Zone.PATIO) {
                        patios++;
                        assertTrue(reach[x][z], "patio inalcanzable en " + x + "," + z);
                    }
                }
            }
            assertTrue(patios >= 4 * 26 * 6 / 2, "cuatro patios: " + patios);
            long spawned = plan.villagers().stream().filter(v -> v.pieceId().equals("patio")).count();
            assertTrue(spawned >= 6, "aldeanos en los patios: " + spawned);
        }
    }

    @Test
    void groundFloorsHoldShopsAndEveryFloorCanHaveANeighbour() {
        int shops = 0;
        int upper = 0;
        for (MesaPlan plan : plans()) {
            shops += plan.pieces().stream().filter(p -> p.spec().id().startsWith("shop_")).count();
            upper += plan.villagers().stream().filter(v -> v.dy() > 0).count();
            for (MesaPlan.VillagerSpawn v : plan.villagers()) {
                assertTrue(v.dy() % 4 == 0, "los pisos son de 4 de alto: " + v);
            }
        }
        assertTrue(shops > plans().size() * 4, "comercios: " + shops);
        assertTrue(upper > plans().size() * 10, "vecinos en pisos: " + upper);
    }

    @Test
    void rowsNeverCrossAChunkInZSoBedsAndDoorsAreNotCut() {
        for (MesaPlan plan : plans()) {
            for (PlacedPiece p : plan.pieces()) {
                if (building(p)) {
                    assertEquals((p.minZ()) / 16, (p.maxZ()) / 16, "hilera en un solo chunk en z: " + p);
                    assertTrue(p.spec().beds() >= 1 || p.spec().id().startsWith("shop_"), "sin camas: " + p.spec().id());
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
