package com.trapicheocity.worldgen.city.mesa;

import com.trapicheocity.worldgen.city.asset.ScatterRandom;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Ciudad de manzanas cerradas sobre la meseta (64x64): cuatro manzanas de 26x26 separadas por avenidas. Cada manzana es un
 * bloque de pisos: un anillo de edificios pegados (norte, sur, oeste y este) alrededor de un patio interior de 8x8 al que
 * solo se entra por el portal de los edificios, como en un bloque de viviendas real.
 *
 * <pre>
 *  x/z:  0 valla | 1-2 calzada | 3 acera | 4..29 manzana | 30 acera | 31-32 calzada | 33 acera | 34..59 manzana
 *        | 60 acera | 61-62 calzada | 63 valla
 *  manzana (26x26): norte (9 de fondo) | oeste (8x9) · patio 8x8 · este (8x9) | sur (9 de fondo)
 * </pre>
 *
 * <ul>
 *   <li>Cada edificio mira con su puerta a la calle que tiene delante, con la acera pegada a su portal. Los edificios
 *       van pegados (medianeras); no hay callejones: el patio es interior.</li>
 *   <li>Cada edificio tiene portal con escalera hasta el último piso y una vivienda por planta (cama, mesa, cofre y un
 *       vecino). Los que dan al patio ({@code _patio}) tienen el pasillo del portal de punta a punta, con puerta al patio.</li>
 *   <li>Algunos edificios de las filas norte y sur llevan un comercio de barrio en la planta baja (panadería, frutería,
 *       chuches, bazar, bar) con toldo y tendero; en una de cada meseta hay una armería.</li>
 *   <li>El patio lleva fuente, setos, bancos, farolas y tres aldeanos de pie: el sitio de los trapicheos.</li>
 *   <li>Una fila entera cae en un solo chunk en el sentido del fondo, así que camas, puertas y escaleras no se parten.</li>
 *   <li>Iluminación: farolas de calle cada 8 bloques en las aceras (nunca delante de una puerta), faroles en cada portal,
 *       piso y tejado, y farolas en el patio.</li>
 * </ul>
 */
public final class CityBlocksStyle implements MesaDistrictStyle {
    private static final long SALT_PLAN = 0xC17B10C5L;
    private static final String CATALOG = "/data/trapicheocity/city/blocks/pieces.json";

    private static final int SIZE = 64;
    private static final int[] BLOCK_START = {4, 34};
    private static final int BLOCK = 26;
    private static final int DEPTH = 9;
    private static final int COURT = 8;
    private static final int LAMP_STEP = 8;

    private static final String[] PALETTES = {"brick", "white", "sand", "gray"};
    private static final int[] FLOORS = {3, 4, 5};
    private static final String[] SHOPS = {"bakery", "grocer", "candy", "bazaar", "bar"};
    private static final double SHOP_CHANCE = 0.5;
    /** Probabilidad de que un piso (por encima de la planta baja) tenga vecino; ahorra aldeanos y evita lag. */
    private static final double UPPER_VILLAGER_CHANCE = 0.65;
    private static final String WEAPONS_SHOP_PREFIX = "shop_weapons";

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
    public String professionOf(String pieceId) {
        return pieceId.startsWith(WEAPONS_SHOP_PREFIX) ? "trapicheo:gunsmith|minecraft:weaponsmith" : null;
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
            int weaponsBlock = rng.nextInt(BLOCK_START.length * BLOCK_START.length);
            int weaponsSide = rng.nextInt(2);
            for (int bx = 0; bx < BLOCK_START.length; bx++) {
                for (int bz = 0; bz < BLOCK_START.length; bz++) {
                    boolean weapons = weaponsBlock == bx * BLOCK_START.length + bz;
                    block(BLOCK_START[bx], BLOCK_START[bz], weapons ? weaponsSide : -1);
                }
            }
            streetLamps();
            return new MesaPlan(site, zones, ground, details, pieces, villagers);
        }

        /** Una manzana: filas norte y sur de 8+10+8, lados oeste y este de 8 y el patio en medio. */
        private void block(int x0, int z0, int weaponsSide) {
            int[] split = {8, 10, 8};
            String[] north = rowIds(split, weaponsSide == 0);
            String[] south = rowIds(split, weaponsSide == 1);
            int x = x0;
            for (int i = 0; i < split.length; i++) {
                place(north[i], Side.NORTH, x, z0);
                place(south[i], Side.SOUTH, x, z0 + BLOCK - DEPTH);
                x += split[i];
            }
            place(sideId(8), Side.WEST, x0, z0 + DEPTH);
            place(sideId(8), Side.EAST, x0 + BLOCK - DEPTH, z0 + DEPTH);
            courtyard(x0 + DEPTH, z0 + DEPTH);
        }

        private String paletteOf(String lastPalette) {
            String palette;
            do {
                palette = PALETTES[rng.nextInt(PALETTES.length)];
            } while (palette.equals(lastPalette));
            return palette;
        }

        private String lastPalette = "";

        private String pickPalette() {
            lastPalette = paletteOf(lastPalette);
            return lastPalette;
        }

        /** Edificios de lado (oeste/este): vivienda de 8 con puerta al patio. */
        private String sideId(int w) {
            return "building_w" + w + "_f" + FLOORS[rng.nextInt(FLOORS.length)] + "_" + pickPalette() + "_patio";
        }

        /**
         * Ids de una fila: las esquinas (8) son viviendas sin puerta al patio o comercio; el del medio (10), que es el que da
         * al patio, es vivienda con puerta al patio o comercio.
         */
        private String[] rowIds(int[] split, boolean withWeapons) {
            String[] ids = new String[split.length];
            int weaponsAt = withWeapons ? rng.nextInt(split.length) : -1;
            for (int i = 0; i < split.length; i++) {
                int w = split[i];
                int floors = FLOORS[rng.nextInt(FLOORS.length)];
                String palette = pickPalette();
                if (i == weaponsAt || rng.nextDouble() < SHOP_CHANCE) {
                    String kind = i == weaponsAt ? "weapons" : SHOPS[rng.nextInt(SHOPS.length)];
                    String shopPalette = rng.nextBoolean() ? "brick" : "sand";
                    ids[i] = "shop_" + kind + "_w" + w + "_f" + floors + "_" + shopPalette;
                } else {
                    boolean patio = w == 10;
                    ids[i] = "building_w" + w + "_f" + floors + "_" + palette + (patio ? "_patio" : "");
                }
            }
            return ids;
        }

        private void place(String id, Side front, int minX, int minZ) {
            PieceSpec spec = catalog.get(id);
            PlacedPiece piece = new PlacedPiece(spec, front.doorRotation(), minX, minZ);
            if (!usableBox(piece)) {
                return; // meseta parcial: sin edificio
            }
            commit(piece);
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
            if (s.id().startsWith("shop_")) {
                doorFronts.add(key(p.localX(1, s.d() - 1), p.localZ(1, s.d() - 1))); // portal de la escalera, a la izquierda
            }
            for (int[] v : s.villagers()) {
                int dy = v.length > 2 ? v[2] : 0;
                if (dy > 0 && rng.nextDouble() >= UPPER_VILLAGER_CHANCE) {
                    continue; // no todos los pisos tienen vecino
                }
                villagers.add(new MesaPlan.VillagerSpawn(p.localX(v[0], v[1]), p.localZ(v[0], v[1]), dy, s.id()));
            }
        }

        /** Patio interior 8x8 (su esquina noroeste en x0,z0): fuente, setos en las esquinas, bancos, farolas y aldeanos. */
        private void courtyard(int x0, int z0) {
            for (int x = x0; x < x0 + COURT; x++) {
                for (int z = z0; z < z0 + COURT; z++) {
                    if (mask.usable(x, z)) {
                        zones[x][z] = Zone.PATIO;
                    }
                }
            }
            deco("fountain", 0, x0 + 2, z0 + 2);
            for (int[] at : new int[][]{{0, 0}, {6, 0}, {0, 6}, {6, 6}}) {
                deco("bush", 0, x0 + at[0], z0 + at[1]);
            }
            deco("bench", 0, x0 + 2, z0);          // junto al lado norte, mira al sur
            deco("bench", 2, x0 + 3, z0 + COURT - 1); // junto al sur, mira al norte
            deco("bench", 3, x0, z0 + 3);          // junto al oeste, mira al este
            deco("bench", 1, x0 + COURT - 1, z0 + 2); // junto al este, mira al oeste
            for (int[] at : new int[][]{{5, 0}, {2, 7}, {0, 2}, {7, 5}}) {
                deco("street_lamp", 0, x0 + at[0], z0 + at[1]);
            }
            for (int[] at : new int[][]{{3, 1}, {4, 6}, {6, 3}}) {
                if (zones[x0 + at[0]][z0 + at[1]] == Zone.PATIO) {
                    villagers.add(new MesaPlan.VillagerSpawn(x0 + at[0], z0 + at[1], 0, "patio"));
                }
            }
        }

        /** Adorno del patio: solo si cabe entero en celdas libres del patio. */
        private void deco(String id, int rotation, int x, int z) {
            PlacedPiece p = new PlacedPiece(catalog.get(id), rotation, x, z);
            for (int cx = p.minX(); cx <= p.maxX(); cx++) {
                for (int cz = p.minZ(); cz <= p.maxZ(); cz++) {
                    if (cx >= SIZE || cz >= SIZE || zones[cx][cz] != Zone.PATIO) {
                        return;
                    }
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
