package com.trapicheocity.worldgen.city.mesa;

import com.trapicheocity.worldgen.city.asset.ScatterRandom;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Ciudad de edificios sobre la meseta (64x64): cuatro manzanas separadas por avenidas. Cada manzana tiene dos hileras de
 * edificios pegados entre sí (medianeras), de espaldas, con un patio interior entre ellas.
 *
 * <pre>
 *  x/z:  0 valla | 1-2 calzada | 3 acera | 4..29 manzana | 30 acera | 31-32 calzada | 33 acera | 34..59 manzana
 *        | 60 acera | 61-62 calzada | 63 valla
 *  manzana (26x26, en z): hilera norte (10) | patio interior (6) | hilera sur (10)
 * </pre>
 *
 * <ul>
 *   <li>Cada edificio mira con su puerta a la calle que tiene delante (la hilera norte al norte, la sur al sur), con la
 *       acera pegada a su portal.</li>
 *   <li>Cada hilera tiene un callejón (2 o 4 bloques de adoquín) entre dos edificios, que lleva de la calle al patio: no
 *       hace falta cruzar ningún edificio para entrar. En el patio hay arriates con árbol, bancos, farolas y dos
 *       aldeanos de pie, el sitio donde se hacen los trapicheos.</li>
 *   <li>Planta baja: apartamento o comercio típico (panadería, frutería, bar, ropa, estanco), con toldo a rayas y tendero.
 *       Cada piso es un apartamento con cama y un vecino.</li>
 *   <li>Una hilera entera cae dentro de un solo chunk en z (4..13, 20..29, 34..43, 50..59), así que las camas (que van a
 *       lo largo de z) y las puertas nunca se parten entre chunks.</li>
 *   <li>Iluminación: farolas de calle cada 8 bloques en las aceras (nunca delante de una puerta) y en el patio, más faroles
 *       en el portal, en cada piso y en el tejado de los edificios.</li>
 * </ul>
 */
public final class CityBlocksStyle implements MesaDistrictStyle {
    private static final long SALT_PLAN = 0xC17B10C5L;
    private static final String CATALOG = "/data/trapicheocity/city/blocks/pieces.json";

    private static final int SIZE = 64;
    private static final int[] BLOCK_START = {4, 34};
    private static final int BLOCK = 26;
    private static final int DEPTH = 10;
    private static final int PATIO = 6;
    private static final int LAMP_STEP = 8;

    private static final String[] PALETTES = {"brick", "white", "sand", "gray"};
    private static final int[] FLOORS = {3, 4, 5};

    /** Reparto de los 26 bloques de ancho de una hilera: anchos de edificio y -N para un callejón de N de ancho. */
    private static final int[][] ROWS = {
            {12, -2, 12}, {8, -2, 8, 8}, {8, 8, -2, 8}, {12, -4, 10}, {10, -4, 12}, {8, -2, 8, 8}
    };
    private static final String[] SHOPS = {"bakery", "grocer", "bar", "clothes", "tobacco"};
    private static final double SHOP_CHANCE = 0.4;
    /** Probabilidad de que un piso (por encima de la planta baja) tenga vecino; el ahorro de aldeanos evita lag. */
    private static final double UPPER_VILLAGER_CHANCE = 0.65;

    private final PieceCatalog catalog = PieceCatalog.load(CATALOG);

    @Override
    public String id() {
        return MesaDistrictStyles.CITY_BLOCKS;
    }

    @Override
    public PieceCatalog catalog() {
        return catalog;
    }

    @Override
    public String templateDir() {
        return "city/blocks/";
    }

    @Override
    public boolean plainsVillagers() {
        return true;
    }

    @Override
    public MesaPlan plan(MesaSite site, MesaMask mask, long worldSeed) {
        return new Builder(site, mask, ScatterRandom.scatterSeed(worldSeed, site.indexX(), site.indexZ(), SALT_PLAN)).build();
    }

    // ------------------------------------------------------------------------------------------------------

    /** Columnas (o filas) de acera: la calzada son las dos siguientes entre dos aceras. */
    private static boolean sidewalkLine(int c) {
        return c == 3 || c == 30 || c == 33 || c == 60;
    }

    private static boolean roadLine(int c) {
        return (c >= 1 && c <= 3) || (c >= 30 && c <= 33) || (c >= 60 && c <= 62);
    }

    private static int blockOf(int c) {
        for (int i = 0; i < BLOCK_START.length; i++) {
            if (c >= BLOCK_START[i] && c < BLOCK_START[i] + BLOCK) {
                return i;
            }
        }
        return -1;
    }

    private final class Builder {
        private final MesaSite site;
        private final MesaMask mask;
        private final Random rng;
        private final Zone[][] zones = new Zone[SIZE][SIZE];
        private final Ground[][] ground = new Ground[SIZE][SIZE];
        private final Detail[][] details = new Detail[SIZE][SIZE];
        private final List<PlacedPiece> pieces = new ArrayList<>();
        private final List<MesaPlan.VillagerSpawn> villagers = new ArrayList<>();
        private final Set<Integer> doorFronts = new HashSet<>();

        Builder(MesaSite site, MesaMask mask, long seed) {
            this.site = site;
            this.mask = mask;
            this.rng = new Random(seed);
        }

        private int key(int lx, int lz) {
            return lx * SIZE + lz;
        }

        MesaPlan build() {
            terrain();
            for (int bx = 0; bx < BLOCK_START.length; bx++) {
                for (int bz = 0; bz < BLOCK_START.length; bz++) {
                    boolean[] open = new boolean[BLOCK];
                    row(BLOCK_START[bx], BLOCK_START[bz], false, open); // hilera norte: puerta al norte
                    row(BLOCK_START[bx], BLOCK_START[bz] + DEPTH + PATIO, true, open); // hilera sur: puerta al sur
                    patio(BLOCK_START[bx], BLOCK_START[bz] + DEPTH, open);
                }
            }
            streetLamps();
            return new MesaPlan(site, zones, ground, details, pieces, villagers);
        }

        /** Acera en las líneas de acera; asfalto en el resto de la calzada y en los cruces con otra calzada. */
        private Ground roadGround(int lx, int lz) {
            boolean rx = roadLine(lx);
            boolean rz = roadLine(lz);
            if (rx && rz) {
                return sidewalkLine(lx) && sidewalkLine(lz) ? Ground.SIDEWALK : Ground.ASPHALT;
            }
            return sidewalkLine(rx ? lx : lz) ? Ground.SIDEWALK : Ground.ASPHALT;
        }

        /** Zona y suelo de cada columna antes de colocar edificios. */
        private void terrain() {
            for (int lx = 0; lx < SIZE; lx++) {
                for (int lz = 0; lz < SIZE; lz++) {
                    details[lx][lz] = Detail.NONE;
                    if (!mask.usable(lx, lz)) {
                        zones[lx][lz] = Zone.UNUSABLE;
                    } else if (lx == 0 || lz == 0 || lx == SIZE - 1 || lz == SIZE - 1) {
                        zones[lx][lz] = Zone.RIM;
                        ground[lx][lz] = Ground.SIDEWALK;
                        details[lx][lz] = Detail.FENCE;
                    } else if (roadLine(lx) || roadLine(lz)) {
                        zones[lx][lz] = Zone.ROAD;
                        ground[lx][lz] = roadGround(lx, lz);
                    } else {
                        // dentro de una manzana: callejón o patio de adoquín (los edificios lo pisan)
                        zones[lx][lz] = Zone.ROAD;
                        ground[lx][lz] = Ground.COBBLESTONE;
                    }
                }
            }
        }

        /**
         * Una hilera de edificios pegados: {@code z0} es la primera fila de la hilera; {@code facesSouth} dice hacia qué
         * calle mira (sur o norte).
         */
        private void row(int x0, int z0, boolean facesSouth, boolean[] open) {
            int[] split = ROWS[rng.nextInt(ROWS.length)];
            int x = x0;
            String lastPalette = "";
            for (int part : split) {
                if (part < 0) {
                    for (int a = 0; a < -part; a++) {
                        open[x - x0 + a] = true; // callejón: queda de adoquín y deja paso al patio
                    }
                    x += -part;
                    continue;
                }
                String palette;
                do {
                    palette = PALETTES[rng.nextInt(PALETTES.length)];
                } while (palette.equals(lastPalette));
                lastPalette = palette;
                String id;
                if (rng.nextDouble() < SHOP_CHANCE) {
                    String shop = SHOPS[rng.nextInt(SHOPS.length)];
                    int shopFloors = 3 + rng.nextInt(2);
                    String shopPalette = rng.nextBoolean() ? "brick" : "sand";
                    id = "shop_" + shop + "_w" + part + "_f" + shopFloors + "_" + shopPalette;
                    palette = shopPalette;
                } else {
                    id = "building_w" + part + "_f" + FLOORS[rng.nextInt(FLOORS.length)] + "_" + palette;
                }
                PieceSpec spec = catalog.get(id);
                PlacedPiece piece = new PlacedPiece(spec, facesSouth ? Side.SOUTH.doorRotation() : Side.NORTH.doorRotation(), x, z0);
                x += part;
                if (!usableBox(piece)) {
                    continue; // meseta parcial: sin edificio, queda el adoquín
                }
                commit(piece);
            }
        }

        private boolean usableBox(PlacedPiece p) {
            if (p.minX() < 0 || p.minZ() < 0 || p.maxX() >= SIZE || p.maxZ() >= SIZE) {
                return false;
            }
            for (int x = p.minX(); x <= p.maxX(); x++) {
                for (int z = p.minZ(); z <= p.maxZ(); z++) {
                    if (!mask.usable(x, z)) {
                        return false;
                    }
                }
            }
            return true;
        }

        private void commit(PlacedPiece p) {
            for (int x = p.minX(); x <= p.maxX(); x++) {
                for (int z = p.minZ(); z <= p.maxZ(); z++) {
                    zones[x][z] = Zone.BUILDING;
                    ground[x][z] = Ground.SIDEWALK;
                }
            }
            pieces.add(p);
            PieceSpec s = p.spec();
            int fx = p.localX(s.frontX(), s.d() - 1);
            int fz = p.localZ(s.frontX(), s.d() - 1);
            doorFronts.add(key(fx, fz));
            for (int[] v : s.villagers()) {
                int dy = v.length > 2 ? v[2] : 0;
                if (dy > 0 && rng.nextDouble() >= UPPER_VILLAGER_CHANCE) {
                    continue; // no todos los pisos tienen vecino
                }
                villagers.add(new MesaPlan.VillagerSpawn(p.localX(v[0], v[1]), p.localZ(v[0], v[1]), dy, s.id()));
            }
        }

        /**
         * Patio interior de una manzana (26x6): arriates con árbol a los lados, bancos pegados a las fachadas traseras, dos
         * farolas y dos aldeanos de pie. Nada tapa la boca de un callejón ({@code open}: columnas libres).
         */
        private void patio(int x0, int z0, boolean[] open) {
            for (int x = x0; x < x0 + BLOCK; x++) {
                for (int z = z0; z < z0 + PATIO; z++) {
                    if (zones[x][z] == Zone.ROAD) {
                        zones[x][z] = Zone.PATIO;
                    }
                }
            }
            PieceSpec planter = catalog.get("planter");
            PieceSpec bench = catalog.get("bench");
            PieceSpec lamp = catalog.get("street_lamp");
            int[][] planters = {{2, 0}, {21, 0}, {2, 3}, {21, 3}};
            for (int[] at : planters) {
                if (rng.nextInt(4) != 0) {
                    decor(planter, 0, x0 + at[0], z0 + at[1], open, x0);
                }
            }
            decor(bench, 2, x0 + 8, z0, open, x0);   // contra la fachada trasera norte, mira al sur
            decor(bench, 0, x0 + 15, z0 + PATIO - 1, open, x0); // contra la sur, mira al norte
            for (int[] at : new int[][]{{6, 2}, {19, 3}, {13, 1}}) {
                decor(lamp, 0, x0 + at[0], z0 + at[1], open, x0);
            }
            for (int[] at : new int[][]{{12, 2}, {14, 3}}) {
                if (zones[x0 + at[0]][z0 + at[1]] == Zone.PATIO) {
                    villagers.add(new MesaPlan.VillagerSpawn(x0 + at[0], z0 + at[1], 0, "patio"));
                }
            }
        }

        private void decor(PieceSpec spec, int rotation, int x, int z, boolean[] open, int x0) {
            PlacedPiece p = new PlacedPiece(spec, rotation, x, z);
            for (int cx = p.minX(); cx <= p.maxX(); cx++) {
                for (int cz = p.minZ(); cz <= p.maxZ(); cz++) {
                    if (cx >= SIZE || cz >= SIZE || zones[cx][cz] != Zone.PATIO || open[cx - x0]) {
                        return;
                    }
                }
            }
            for (PlacedPiece o : pieces) {
                if (!o.spec().kind().equals("building") && o.minX() <= p.maxX() + 1 && p.minX() <= o.maxX() + 1
                        && o.minZ() <= p.maxZ() + 1 && p.minZ() <= o.maxZ() + 1) {
                    return; // separado al menos un bloque de otro adorno
                }
            }
            for (int cx = p.minX(); cx <= p.maxX(); cx++) {
                for (int cz = p.minZ(); cz <= p.maxZ(); cz++) {
                    zones[cx][cz] = Zone.BUILDING;
                }
            }
            pieces.add(p);
        }

        /** Farolas cada {@value #LAMP_STEP} bloques en las aceras y en los callejones, nunca delante de una puerta. */
        private void streetLamps() {
            PieceSpec lamp = catalog.get("street_lamp");
            for (int c = 4; c < SIZE - 3; c++) {
                if (c % LAMP_STEP != 4) {
                    continue;
                }
                for (int line : new int[]{3, 30, 33, 60}) {
                    lamp(lamp, c, line);   // aceras que corren a lo largo de x
                    lamp(lamp, line, c);   // aceras que corren a lo largo de z
                }
            }
        }

        private void lamp(PieceSpec lamp, int lx, int lz) {
            if (lx < 1 || lz < 1 || lx >= SIZE - 1 || lz >= SIZE - 1 || zones[lx][lz] != Zone.ROAD) {
                return;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (doorFronts.contains(key(lx + dx, lz + dz))) {
                        return;
                    }
                }
            }
            PlacedPiece p = new PlacedPiece(lamp, 0, lx, lz);
            for (PlacedPiece o : pieces) {
                if (o.spec().id().equals("street_lamp") && Math.abs(o.minX() - lx) + Math.abs(o.minZ() - lz) < 5) {
                    return;
                }
            }
            zones[lx][lz] = Zone.BUILDING;
            pieces.add(p);
        }
    }
}
