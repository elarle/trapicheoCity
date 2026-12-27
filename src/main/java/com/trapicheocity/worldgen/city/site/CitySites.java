package com.trapicheocity.worldgen.city.site;

import com.trapicheocity.worldgen.city.CityConfig;

import java.util.HashMap;
import java.util.Map;

/**
 * Decide qué celdas de la rejilla de ciudades son ciudad de verdad y qué le toca a cada columna del mundo.
 *
 * <p>Una ciudad es el <b>núcleo</b> de una celda (calle oeste y norte, meseta de 64 x 64 y calle este y sur: 96 x 96) más un
 * <b>margen</b> de {@link #MARGIN} bloques alrededor que el mod reperfila para empalmar con el terreno. Todo o nada: un núcleo
 * nunca queda cortado por el bioma (antes, el bioma city salía de la climática y cortaba mesetas y patios por la mitad).
 * Una celda es ciudad si el núcleo cae casi entero en la región city y el terreno es parejo ({@link Probe}).
 *
 * <p>Sin estado compartido: cada instancia memoriza sus celdas y se usa desde un solo hilo.
 */
public final class CitySites {
    /** Anchura del margen que empalma con el terreno natural (bloques). */
    public static final int MARGIN = 32;
    /** Muestras (de 9 por núcleo) que tienen que ser de región city. */
    static final int MIN_CITY_SAMPLES = 6;
    /** Diferencia máxima de «profundidad» climática entre las muestras (0,07 son unos 9 bloques de relieve). */
    static final double MAX_DEPTH_RANGE = 0.07;
    /** Profundidad climática media aceptada: calibrada con mundos reales, -0,10 es terreno a y 62 y 0,0 a y 70 (la ciudad está a 64 a 72). */
    static final double MIN_DEPTH = -0.105;
    static final double MAX_DEPTH = 0.0;

    /** El mundo sin recortar: región city de la climática y profundidad climática en una columna. */
    public interface Probe {
        boolean cityRegion(int blockX, int blockZ);

        double depth(int blockX, int blockZ);
    }

    public enum Role { NONE, MARGIN, CORE }

    private final int period;
    private final int core;
    private final Probe probe;
    private final Map<Long, Boolean> selected = new HashMap<>();

    public CitySites(CityConfig config, Probe probe) {
        this.period = config.periodBlocks();
        this.core = config.periodBlocks() + 16;
        this.probe = probe;
    }

    /** ¿Es la celda (ix, iz) una ciudad? */
    public boolean selected(int ix, int iz) {
        return selected.computeIfAbsent(((long) ix << 32) ^ (iz & 0xffffffffL), k -> evaluate(ix, iz));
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

    private boolean evaluate(int ix, int iz) {
        double[] st = stats(ix, iz);
        double mean = (st[1] + st[2]) / 2;
        return st[3] == 1 && st[0] >= MIN_CITY_SAMPLES && st[2] - st[1] <= MAX_DEPTH_RANGE && mean >= MIN_DEPTH && mean <= MAX_DEPTH;
    }

    /** Distancia en bloques (norma del máximo) de la columna al núcleo más cercano de una ciudad; 0 si está dentro. */
    public int distanceToCore(int x, int z) {
        int best = Integer.MAX_VALUE;
        int cx = Math.floorDiv(x, period);
        int cz = Math.floorDiv(z, period);
        for (int ix = cx - 2; ix <= cx + 1; ix++) {
            for (int iz = cz - 2; iz <= cz + 1; iz++) {
                int dx = Math.max(Math.max(ix * period - x, x - (ix * period + core - 1)), 0);
                int dz = Math.max(Math.max(iz * period - z, z - (iz * period + core - 1)), 0);
                int d = Math.max(dx, dz);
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
