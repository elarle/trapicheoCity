package com.trapicheocity.worldgen.city.site;

import com.trapicheocity.worldgen.city.CityConfig;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Decide qué celdas de la rejilla de ciudades son ciudad de verdad y qué le toca a cada columna del mundo.
 *
 * <p>Una ciudad es el <b>núcleo</b> de una celda (calle oeste y norte, meseta de 64 x 64 y calle este y sur: 96 x 96) más un
 * <b>margen</b> de {@link #MARGIN} bloques alrededor que el mod reperfila para empalmar con el terreno. Todo o nada: un núcleo
 * nunca queda cortado por el bioma (antes, el bioma city salía de la climática y cortaba mesetas y patios por la mitad).
 * Una celda es ciudad si el núcleo cae casi entero en la región city y el terreno es parejo ({@link Probe}).
 *
 * <p>Función pura de la semilla (climática y regiones): no mira chunks, así que da igual el orden de generación. Se puede usar desde
 * varios hilos: {@code ServerLevel} guarda un solo resolvedor de biomas para toda la vida del mundo y lo comparten los hilos de
 * generación.
 */
public final class CitySites {
    /** Anchura del margen que empalma con el terreno natural (bloques). */
    public static final int MARGIN = 32;
    /** Franja junto al núcleo que sigue siendo bioma city (múltiplo de 4): sin árboles pegados a la acera. El resto del margen, natural. */
    static final int BIOME_BAND = 4;
    /** Muestras (de 9 por núcleo) que tienen que ser de región city. */
    static final int MIN_CITY_SAMPLES = 6;
    /** Diferencia máxima de «profundidad» climática entre las muestras (0,07 son unos 9 bloques de relieve). */
    static final double MAX_DEPTH_RANGE = 0.60;
    /** Profundidad climática media aceptada: calibrada con mundos reales, -0,10 es terreno a y 62 y 0,0 a y 70 (la ciudad está a 64 a 72). */
    static final double MIN_DEPTH = -0.30;
    static final double MAX_DEPTH = 0.38;

    /** Profundidad máxima en el anillo exterior del margen: por encima (unos 20 bloques sobre la calle) el talud sería un muro. */
    static final double MAX_RING_DEPTH = 0.45;
    /** Por debajo, la columna queda bajo el mar; con más de {@link #MAX_WET} (de 17 muestras) la ciudad sería una isla artificial. */
    static final double WET_DEPTH = -0.12;
    static final int MAX_WET = 13;
    static final int MAX_RISE = 60; // bloques sobre la calle

    /** El mundo sin recortar: región city de la climática y profundidad climática en una columna. */
    public interface Probe {
        boolean cityRegion(int blockX, int blockZ);

        double depth(int blockX, int blockZ);

        /** ¿Hay terreno de verdad (con el ruido 3D, que la profundidad no ve: riscos de sabana azotada) en ese punto? */
        default boolean solid(int blockX, int blockY, int blockZ) {
            return false;
        }
    }

    public enum Role { NONE, MARGIN, CORE }

    /**
     * Celdas mínimas de una ciudad: las aptas que forman un grupo menor (ciudades sueltas de una o dos celdas, que quedaban pequeñas
     * al lado de un bioma) no se construyen. Con 12 celdas, una ciudad mide al menos unos 250 x 250 bloques.
     */
    public static final int DEFAULT_MIN_CELLS = 12;

    private final int period;
    private final int core;
    private final int street;
    private final Probe probe;
    private final int minCells;
    private final Map<Long, Boolean> groundOk = new ConcurrentHashMap<>();
    private final Map<Long, Boolean> selected = new ConcurrentHashMap<>();

    public CitySites(CityConfig config, Probe probe) {
        this(config, probe, 1);
    }

    public CitySites(CityConfig config, Probe probe, int minCells) {
        this.minCells = Math.max(1, minCells);
        this.period = config.periodBlocks();
        this.core = config.periodBlocks() + 16;
        this.street = config.cityHeight() + 1;
        this.probe = probe;
    }

    /** ¿Es la celda (ix, iz) una ciudad? */
    public boolean selected(int ix, int iz) {
        long key = ((long) ix << 32) ^ (iz & 0xffffffffL);
        Boolean known = selected.get(key);
        if (known == null) {
            known = evaluate(ix, iz);
            selected.put(key, known);
        }
        return known;
    }

    /** {muestras city, profundidad minima, maxima, centro es city (1/0)} del nucleo de la celda; para ajustar los umbrales. */
    public double[] stats(int ix, int iz) {
        int city = 0;
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        boolean center = false;
        for (int a = 0; a < 3; a++) {
            for (int b = 0; b < 3; b++) {
                int x = ix * period + 8 + a * (core - 16) / 2;
                int z = iz * period + 8 + b * (core - 16) / 2;
                if (probe.cityRegion(x, z)) {
                    city++;
                    center |= a == 1 && b == 1;
                }
                double d = probe.depth(x, z);
                min = Math.min(min, d);
                max = Math.max(max, d);
            }
        }
        return new double[]{city, min, max, center ? 1 : 0};
    }

    /** {profundidad máxima del anillo exterior del margen, muestras bajo el mar entre el núcleo y el anillo}. */
    public double[] ring(int ix, int iz) {
        double max = -Double.MAX_VALUE;
        int wet = 0;
        int reach = core + 2 * MARGIN;
        for (int a = 0; a < 5; a++) {
            for (int b = 0; b < 5; b++) {
                boolean edge = a == 0 || b == 0 || a == 4 || b == 4;
                if (!edge && (a == 2 || b == 2)) continue; // 16 del anillo y 4 del núcleo
                double d = probe.depth(ix * period - MARGIN + a * (reach - 1) / 4, iz * period - MARGIN + b * (reach - 1) / 4);
                if (edge) max = Math.max(max, d);
                if (d < WET_DEPTH) wet++;
            }
        }
        return new double[]{max, wet};
    }

    /** ¿Hay un risco en el borde exterior del margen? El talud tendría que subir más de {@link #MAX_RISE} bloques en 32. */
    private boolean cliff(int ix, int iz) {
        int reach = core + 2 * MARGIN;
        for (int k = 0; k <= 8; k++) {
            int along = k * (reach - 1) / 8 - MARGIN;
            for (int side : new int[]{-MARGIN, core + MARGIN - 1}) {
                for (int rise = MAX_RISE; rise <= MAX_RISE + 24; rise += 12) {
                    int y = street + rise;
                    if (probe.solid(ix * period + along, y, iz * period + side)
                            || probe.solid(ix * period + side, y, iz * period + along)) return true;
                }
            }
        }
        return false;
    }

    /** Por qué una celda no es ciudad (o {@link #OK}); para los mapas de calibración. */
    public enum Verdict { OK, NO_REGION, FEW_SAMPLES, ROUGH, TOO_LOW, TOO_HIGH, RING_HIGH, WET, CLIFF, SMALL }

    private boolean evaluate(int ix, int iz) {
        return verdict(ix, iz) == Verdict.OK;
    }

    private boolean groundOk(int ix, int iz) {
        long key = ((long) ix << 32) ^ (iz & 0xffffffffL);
        Boolean known = groundOk.get(key);
        if (known == null) {
            known = groundVerdict(ix, iz) == Verdict.OK;
            groundOk.put(key, known);
        }
        return known;
    }

    /** ¿Forma la celda, con sus vecinas aptas (4 direcciones), un grupo de al menos {@link #minCells} celdas? Función pura de la semilla. */
    private boolean bigEnough(int ix, int iz) {
        if (minCells <= 1) return true;
        java.util.Set<Long> seen = new java.util.HashSet<>();
        java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
        queue.add(new int[]{ix, iz});
        seen.add(((long) ix << 32) ^ (iz & 0xffffffffL));
        while (!queue.isEmpty()) {
            if (seen.size() >= minCells) return true;
            int[] c = queue.poll();
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int nx = c[0] + d[0];
                int nz = c[1] + d[1];
                long key = ((long) nx << 32) ^ (nz & 0xffffffffL);
                if (seen.contains(key) || !groundOk(nx, nz)) continue;
                seen.add(key);
                queue.add(new int[]{nx, nz});
            }
        }
        return seen.size() >= minCells;
    }

    /** ¿Es la columna región city de la climática (sin recortar)? */
    public boolean regionAt(int x, int z) {
        return probe.cityRegion(x, z);
    }

    public Verdict verdict(int ix, int iz) {
        Verdict ground = groundVerdict(ix, iz);
        if (ground == Verdict.OK && !bigEnough(ix, iz)) return Verdict.SMALL;
        return ground;
    }

    private Verdict groundVerdict(int ix, int iz) {
        Verdict own = eligible(ix, iz);
        if (own != Verdict.OK) return own;
        // Una celda rodeada de celdas aptas es el interior de una ciudad grande: el núcleo se reconstruye entero (se aplana lo que
        // haya, río o colina), así que ni el relieve ni el agua del anillo importan, porque no tiene talud hacia fuera. Solo las
        // celdas del borde necesitan un margen que empalme con el terreno natural.
        if (interior(ix, iz)) return Verdict.OK;
        double[] ring = ring(ix, iz);
        if (ring[0] > MAX_RING_DEPTH) return Verdict.RING_HIGH;
        if (ring[1] > MAX_WET) return Verdict.WET;
        return cliff(ix, iz) ? Verdict.CLIFF : Verdict.OK;
    }

    /** ¿Están las ocho celdas vecinas aptas? */
    private boolean interior(int ix, int iz) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if ((dx != 0 || dz != 0) && eligible(ix + dx, iz + dz) != Verdict.OK) return false;
            }
        }
        return true;
    }

    private final Map<Long, Verdict> eligibleCache = new ConcurrentHashMap<>();

    /** Criterio del propio núcleo (región city, nivel del terreno), sin mirar el margen ni a los vecinos. */
    Verdict eligible(int ix, int iz) {
        long key = ((long) ix << 32) ^ (iz & 0xffffffffL);
        Verdict known = eligibleCache.get(key);
        if (known == null) {
            known = computeEligible(ix, iz);
            eligibleCache.put(key, known);
        }
        return known;
    }

    private Verdict computeEligible(int ix, int iz) {
        // el centro primero: descarta casi todas las celdas con una sola muestra
        if (!probe.cityRegion(ix * period + core / 2, iz * period + core / 2)) return Verdict.NO_REGION;
        double[] st = stats(ix, iz);
        double mean = (st[1] + st[2]) / 2;
        if (st[3] != 1 || st[0] < MIN_CITY_SAMPLES) return Verdict.FEW_SAMPLES;
        if (st[2] - st[1] > MAX_DEPTH_RANGE) return Verdict.ROUGH;
        if (mean < MIN_DEPTH) return Verdict.TOO_LOW;
        if (mean > MAX_DEPTH) return Verdict.TOO_HIGH;
        return Verdict.OK;
    }

    /** ¿Lleva la columna el bioma city? Núcleo y {@link #BIOME_BAND} bloques; más allá, el bioma natural llega hasta la ciudad. */
    public boolean cityBiome(int x, int z) {
        return distanceToCore(x, z) <= BIOME_BAND;
    }

    /** Distancia recta (esquinas redondeadas) al núcleo más cercano, para el perfil del margen; infinito si pasa de {@link #MARGIN}. */
    public double skirtDistance(int x, int z) {
        double best = Double.POSITIVE_INFINITY;
        int cx = Math.floorDiv(x, period);
        int cz = Math.floorDiv(z, period);
        for (int ix = cx - 2; ix <= cx + 1; ix++) {
            for (int iz = cz - 2; iz <= cz + 1; iz++) {
                double d = Math.hypot(outside(x, ix * period), outside(z, iz * period));
                if (d < best && d <= MARGIN && selected(ix, iz)) best = d;
            }
        }
        return best;
    }

    /** ¿Toca el rectángulo algún núcleo ampliado en {@code pad} bloques? */
    public boolean touches(int minX, int minZ, int maxX, int maxZ, int pad) {
        for (int ix = Math.floorDiv(minX - pad - core, period); ix <= Math.floorDiv(maxX + pad, period); ix++) {
            for (int iz = Math.floorDiv(minZ - pad - core, period); iz <= Math.floorDiv(maxZ + pad, period); iz++) {
                boolean overlap = minX <= ix * period + core - 1 + pad && maxX >= ix * period - pad
                        && minZ <= iz * period + core - 1 + pad && maxZ >= iz * period - pad;
                if (overlap && selected(ix, iz)) return true;
            }
        }
        return false;
    }

    private int outside(int v, int coreMin) {
        return Math.max(Math.max(coreMin - v, v - (coreMin + core - 1)), 0);
    }

    /** Distancia en bloques (norma del máximo) de la columna al núcleo más cercano de una ciudad; 0 si está dentro. */
    public int distanceToCore(int x, int z) {
        int best = Integer.MAX_VALUE;
        int cx = Math.floorDiv(x, period);
        int cz = Math.floorDiv(z, period);
        for (int ix = cx - 2; ix <= cx + 1; ix++) {
            for (int iz = cz - 2; iz <= cz + 1; iz++) {
                int d = Math.max(outside(x, ix * period), outside(z, iz * period));
                if (d < best && d <= MARGIN && selected(ix, iz)) best = d;
            }
        }
        return best;
    }

    public Role role(int x, int z) {
        int d = distanceToCore(x, z);
        return d == 0 ? Role.CORE : d <= MARGIN ? Role.MARGIN : Role.NONE;
    }
}
