package com.trapicheocity.debug;

import com.trapicheocity.worldgen.city.CityConfig;
import com.trapicheocity.worldgen.city.site.CitySites;
import com.trapicheocity.worldgen.city.site.SnapGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Solo desarrollo ({@code -Dtour=bordes}): puntos de vista del borde de las ciudades más cercanas, para ver el empalme con el terreno. */
final class CityEdgeTour {
    private static final int CITIES = 4;
    private static final int SEARCH = 60;

    private CityEdgeTour() {}

    /** x, y, z, yaw, pitch por vista. */
    static List<double[]> views(ServerLevel level, BlockPos around) {
        CityConfig config = CityConfig.defaults();
        CitySites sites = SnapGuard.sites(level.getChunkSource().getGenerator().getBiomeSource(), level.getChunkSource().randomState());
        int period = config.periodBlocks();
        int cx = Math.floorDiv(around.getX(), period);
        int cz = Math.floorDiv(around.getZ(), period);
        List<int[]> cells = new ArrayList<>();
        for (int ix = cx - SEARCH; ix <= cx + SEARCH; ix++) {
            for (int iz = cz - SEARCH; iz <= cz + SEARCH; iz++) {
                if (sites.selected(ix, iz)) cells.add(new int[]{ix, iz});
            }
        }
        cells.sort(Comparator.comparingInt(c -> (c[0] - cx) * (c[0] - cx) + (c[1] - cz) * (c[1] - cz)));
        List<int[]> chosen = new ArrayList<>();
        for (int[] cell : cells) { // una por ciudad: separadas al menos seis celdas
            if (chosen.size() < CITIES && chosen.stream().allMatch(o -> Math.max(Math.abs(o[0] - cell[0]), Math.abs(o[1] - cell[1])) >= 6)) {
                chosen.add(cell);
            }
        }
        List<double[]> views = new ArrayList<>();
        for (int[] cell : chosen) {
            double x = cell[0] * period + 48.5;
            double z = cell[1] * period + 48.5;
            double y = config.cityHeight() + 2;
            views.add(new double[]{x - 95, y + 60, z - 95, -45, 32});
            views.add(new double[]{x + 95, y + 60, z + 95, 135, 32});
            views.add(new double[]{x + 95, y + 60, z - 95, 45, 32});
            views.add(new double[]{x - 45, y, z - 30, 100, 0});       // desde la acera oeste, mirando al campo
            views.add(new double[]{x + 45, y, z + 30, -80, 0});       // desde la acera este
            views.add(new double[]{x + 10, y + 3, z - 60, 0, 5});     // desde el margen norte hacia la calle
            views.add(new double[]{x, y + 30, z - 12, 0, 60});        // patio desde arriba
        }
        return views;
    }
}
