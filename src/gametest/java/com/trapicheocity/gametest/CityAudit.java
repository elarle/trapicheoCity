package com.trapicheocity.gametest;

import com.trapicheocity.worldgen.ModBiomes;
import com.trapicheocity.worldgen.city.CityConfig;
import com.trapicheocity.worldgen.city.site.CitySites;
import com.trapicheocity.worldgen.city.site.SnapGuard;
import com.trapicheocity.worldgen.city.site.StreetTrim;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Genera de verdad (terreno natural, TerraBlender, mixins) las ciudades mas cercanas al origen y cuenta lo roto:
 * farolas partidas, vegetacion de vanilla dentro de la ciudad, agua cortada, acantilados en el borde del bioma, tierra cruda
 * junto a calles y mesetas y mesetas cortadas por el bioma.
 */
final class CityAudit {
    static final int EXAMPLES = 4;
    private final ServerLevel level;
    private final CityConfig config = CityConfig.defaults();
    private final Map<Long, Boolean> columnCache = new java.util.HashMap<>();

    private final CitySites sites;

    CityAudit(ServerLevel level) {
        this.level = level;
        this.sites = SnapGuard.sites(level.getChunkSource().getGenerator().getBiomeSource(), level.getChunkSource().randomState());
    }

    record Report(int ix, int iz, Map<String, Integer> counts, Map<String, List<String>> examples) {}

    /** Celdas que son ciudad, las mas cercanas al origen primero. */
    List<int[]> findCells(int radius) {
        int period = config.periodBlocks();
        int lim = Math.floorDiv(radius, period);
        List<int[]> cells = new ArrayList<>();
        for (int ix = -lim; ix <= lim; ix++) {
            for (int iz = -lim; iz <= lim; iz++) {
                if (sites.selected(ix, iz)) cells.add(new int[]{ix, iz});
            }
        }
        cells.sort((a, b) -> Long.compare((long) a[0] * a[0] + (long) a[1] * a[1], (long) b[0] * b[0] + (long) b[1] * b[1]));
        return cells;
    }

    Report audit(int ix, int iz, int margin) {
        int r = config.mesaRange();
        int first = -margin;
        int span = r + 1 + 2 * margin;
        for (int dx = 0; dx < span; dx++) {
            for (int dz = 0; dz < span; dz++) {
                level.getChunkSource().getChunk(ix * r + first + dx, iz * r + first + dz, true);
            }
        }
        int minX = (ix * r + first) << 4;
        int minZ = (iz * r + first) << 4;
        int maxX = ((ix * r + first + span) << 4) - 1;
        int maxZ = ((iz * r + first + span) << 4) - 1;
        int minY = config.cityHeight() - 8;
        int maxY = config.cityHeight() + 110;
        Map<String, Integer> counts = new TreeMap<>();
        Map<String, List<String>> examples = new LinkedHashMap<>();
        List<BlockPos> heads = new ArrayList<>();
        Set<BlockPos> lampBlocks = new HashSet<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                boolean city = isCityColumn(x, z);
                boolean core = sites.role(x, z) == CitySites.Role.CORE;
                boolean inSkirt = sites.role(x, z) == CitySites.Role.MARGIN;
                boolean patioOrBuilding = insideMesa(x, z);
                for (int y = minY; y <= maxY; y++) {
                    pos.set(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir()) continue;
                    if (state.is(Blocks.SHROOMLIGHT)) heads.add(pos.immutable());
                    // las copas del margen pueden volar sobre la acera de fuera, por encima de la altura de paso
                    if (core && StreetTrim.isWildTree(state) && (y <= config.cityHeight() + StreetTrim.CLEARANCE || insideBy(x, z, 8))) {
                        add(counts, examples, "vegetacion", pos);
                    }
                    if (city && y > config.cityHeight() + 2 && state.is(Blocks.WATER) && state.getFluidState().isSource()) {
                        for (Direction d : Direction.Plane.HORIZONTAL) {
                            if (level.getBlockState(pos.relative(d)).isAir()) {
                                add(counts, examples, "agua", pos);
                                break;
                            }
                        }
                    }
                    if (!patioOrBuilding && (state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.COARSE_DIRT)
                            || state.is(Blocks.PODZOL)) && core) {
                        for (Direction d : Direction.Plane.HORIZONTAL) {
                            if (level.getBlockState(pos.relative(d)).isAir()) {
                                add(counts, examples, "tierra", pos);
                                break;
                            }
                        }
                    }
                }
                if (!city && core && (x & 3) == 0 && (z & 3) == 0) {
                    BlockState s = level.getBlockState(pos.set(x, config.cityHeight() + 1, z));
                    if (s.is(Blocks.STONE) || s.is(Blocks.STONE_BRICKS)) add(counts, examples, "bioma", pos);
                }
                if (inSkirt) {
                    int a = surface(x, z);
                    // el margen lleva la capa de su bioma: nada de roca pelada (los acantilados naturales de piedra no cuentan)
                    if (sites.skirtDistance(x, z) < CitySites.MARGIN - 6 && level.getBlockState(pos.set(x, a, z)).is(Blocks.STONE)) {
                        add(counts, examples, "roca", pos);
                    }
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        int ox = x + d.getStepX();
                        int oz = z + d.getStepZ();
                        if (sites.role(ox, oz) != CitySites.Role.MARGIN) continue;
                        int step = Math.abs(a - surface(ox, oz));
                        if (step >= 6 && Math.abs(natural(x, z) - natural(ox, oz)) < 4) {
                            add(counts, examples, "pendiente", pos.set(x, a, z));
                            break;
                        }
                    }
                }
            }
        }
        for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
            for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
                if (sites.role((cx << 4) + 8, (cz << 4) + 8) == CitySites.Role.NONE) continue;
                for (var structure : level.getChunk(cx, cz).getAllReferences().entrySet()) {
                    structure.getValue().forEach(key -> {
                        var start = level.getChunk(net.minecraft.world.level.ChunkPos.getX(key), net.minecraft.world.level.ChunkPos.getZ(key))
                                .getStartForStructure(structure.getKey());
                        if (start == null) return;
                        for (var piece : start.getPieces()) {
                            var box = piece.getBoundingBox();
                            if (box.maxY() >= config.cityHeight() - 10 && sites.touches(box.minX(), box.minZ(), box.maxX(), box.maxZ(), 0)) {
                                add(counts, examples, "estructuras", box.getCenter());
                                return;
                            }
                        }
                    });
                }
            }
        }
        for (BlockPos head : heads) {
            String why = lampProblem(head);
            if (why == null) {
                lampBlocks.add(head);
                for (Direction d : Direction.Plane.HORIZONTAL) lampBlocks.add(head.relative(d));
                lampBlocks.add(head.below(4));
            } else {
                add(counts, examples, "farolas", head);
                if (counts.get("farolas") <= 3) {
                    System.out.println("AUDIT farola partida " + head + ": " + why);
                    for (int dy = 0; dy >= -5; dy -= 5) {
                        StringBuilder sb = new StringBuilder("AUDIT   y=" + (head.getY() + dy) + "\n");
                        for (int dz = -8; dz <= 8; dz++) {
                            for (int dx = -8; dx <= 8; dx++) {
                                String n = level.getBlockState(head.offset(dx, dy, dz)).getBlock().toString();
                                String nm = n.substring(16, n.length() - 1);
                                sb.append(nm.startsWith("air") ? " ." : nm.startsWith("shroom") ? " S" : nm.startsWith("mangrove_trap") ? " T" : nm.startsWith("stone_brick_stair") ? " s" : nm.startsWith("stone_brick") ? " B" : nm.contains("concrete") ? " C" : nm.contains("spruce") ? " p" : " #");
                            }
                            sb.append('\n');
                        }
                        System.out.println(sb);
                    }
                }
            }
        }
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = minY; y <= maxY; y++) {
                    pos.set(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (state.is(Blocks.MANGROVE_TRAPDOOR) && state.getValue(BlockStateProperties.OPEN) && !lampBlocks.contains(pos) && !nearHead(pos)) {
                        add(counts, examples, "farolas", pos);
                        System.out.println("AUDIT trampilla suelta " + pos + " " + state + " vecinos: " + level.getBlockState(pos.east()).getBlock() + " " + level.getBlockState(pos.west()).getBlock() + " " + level.getBlockState(pos.north()).getBlock() + " " + level.getBlockState(pos.south()).getBlock() + " arriba " + level.getBlockState(pos.above()).getBlock() + " abajo " + level.getBlockState(pos.below()).getBlock());
                    } else if (state.is(Blocks.STONE_BRICK_WALL) && level.getBlockState(pos.below()).is(Blocks.SPRUCE_LOG)
                            && !lampBlocks.contains(pos) && !level.getBlockState(pos.above(4)).is(Blocks.SHROOMLIGHT)) {
                        add(counts, examples, "farolas", pos);
                        if (counts.get("farolas") <= 2) {
                            StringBuilder sb = new StringBuilder("AUDIT poste sin cabeza " + pos + " sobre:");
                            for (int k = -1; k <= 6; k++) sb.append(' ').append(level.getBlockState(pos.above(k)).getBlock().toString().substring(16));
                            System.out.println(sb);
                        }
                    }
                }
            }
        }
        return new Report(ix, iz, counts, examples);
    }

    private boolean insideBy(int x, int z, int d) {
        return sites.role(x - d, z - d) == CitySites.Role.CORE && sites.role(x + d, z + d) == CitySites.Role.CORE
                && sites.role(x - d, z + d) == CitySites.Role.CORE && sites.role(x + d, z - d) == CitySites.Role.CORE;
    }

    private boolean insideMesa(int x, int z) {
        int period = config.periodBlocks();
        int lx = Math.floorMod(x, period) - 16;
        int lz = Math.floorMod(z, period) - 16;
        return lx >= 0 && lz >= 0 && lx < period - 16 && lz < period - 16;
    }

    private int natural(int x, int z) {
        return level.getChunkSource().getGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level,
                level.getChunkSource().randomState()) - 1;
    }

    /** Resumen del terreno natural bajo el nucleo y el margen (para ajustar la eleccion de sitios). */
    /** Tabla para ajustar los umbrales: profundidad climatica del nucleo frente al relieve natural real. */
    void calibrate(int radius, int limit) {
        int period = config.periodBlocks();
        int lim = Math.floorDiv(radius, period);
        int printed = 0;
        for (int ix = -lim; ix <= lim && printed < limit; ix++) {
            for (int iz = -lim; iz <= lim && printed < limit; iz++) {
                double[] st = sites.stats(ix, iz);
                if (st[3] != 1 || st[0] < 6) continue;
                int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
                long sum = 0;
                int n = 0;
                for (int x = 0; x < period + 16; x += 12) {
                    for (int z = 0; z < period + 16; z += 12) {
                        int h = natural(ix * period + x, iz * period + z);
                        min = Math.min(min, h);
                        max = Math.max(max, h);
                        sum += h;
                        n++;
                    }
                }
                printed++;
                System.out.printf("CALIB celda %d,%d muestrasCity=%d depth=[%.3f..%.3f] media=%.3f natural=%d..%d (rango %d, media %d) seleccionada=%b%n",
                        ix, iz, (int) st[0], st[1], st[2], (st[1] + st[2]) / 2, min, max, max - min, sum / n, sites.selected(ix, iz));
            }
        }
    }

    /** Volcado por celda con centro en region city (para elegir umbrales): muestras, profundidad del nucleo y del anillo y relieve real. */
    void dump(long seed, int radius, java.io.PrintWriter out) {
        int period = config.periodBlocks();
        int lim = Math.floorDiv(radius, period);
        for (int ix = -lim; ix <= lim; ix++) {
            for (int iz = -lim; iz <= lim; iz++) {
                double[] st = sites.stats(ix, iz);
                if (st[3] != 1) continue;
                double[] ring = sites.ring(ix, iz);
                int[] core = {999, -999, 999, -999, 0};
                for (int a = -4; a <= 9; a++) {
                    for (int b = -4; b <= 9; b++) {
                        boolean in = a >= 0 && b >= 0 && a <= 5 && b <= 5;
                        if (((a | b) & 1) != 0) continue;
                        int h = natural(ix * period + a * 16 + 8, iz * period + b * 16 + 8);
                        int k = in ? 0 : 2;
                        core[k] = Math.min(core[k], h);
                        core[k + 1] = Math.max(core[k + 1], h);
                        if (h < 62) core[4]++;
                    }
                }
                out.printf(java.util.Locale.ROOT, "%d,%d,%d,%d,%.4f,%.4f,%d,%d,%d,%d,%d,%b,%.4f,%.0f%n", seed, ix, iz, (int) st[0], st[1], st[2],
                        core[0], core[1], core[2], core[3], core[4], sites.selected(ix, iz), ring[0], ring[1]);
            }
        }
    }

    /** Mapa de la region y de las celdas (para tools/city_map): region.txt-like grid, cells.csv-like verdicts, biomas vanilla. */
    void mapWorld(long seed, int radius, java.io.File dir) throws java.io.IOException {
        int period = config.periodBlocks();
        int lim = Math.floorDiv(radius, period);
        int step = 20;
        var source = level.getChunkSource().getGenerator().getBiomeSource();
        var sampler = level.getChunkSource().randomState().createClimateSampler(net.minecraft.world.level.levelgen.densityfunction.SamplerContext.EMPTY_UNCACHED);
        var resolver = source.createResolver(sampler);
        Map<String, Character> glyphs = new LinkedHashMap<>();
        try (var cells = new java.io.PrintWriter(new java.io.File(dir, "cells_" + seed + ".csv"));
             var grid = new java.io.PrintWriter(new java.io.File(dir, "grid_" + seed + ".txt"))) {
            cells.println("ix,iz,verdict,selected,samples,dmin,dmax,wetReal,hmin,hmax");
            for (int ix = -lim; ix <= lim; ix++) {
                for (int iz = -lim; iz <= lim; iz++) {
                    double[] st = sites.stats(ix, iz);
                    int wet = 0, hmin = 999, hmax = -999;
                    if (sites.regionAt(ix * period + 48, iz * period + 48) && "WET".equals(sites.verdict(ix, iz).name())) {
                        for (int a = 0; a < 5; a++) {
                            for (int b = 0; b < 5; b++) {
                                int h = natural(ix * period - 32 + a * 40, iz * period - 32 + b * 40);
                                if (h < 62) wet++;
                                hmin = Math.min(hmin, h);
                                hmax = Math.max(hmax, h);
                            }
                        }
                    }
                    cells.printf(java.util.Locale.ROOT, "%d,%d,%s,%d,%d,%.3f,%.3f,%d,%d,%d%n", ix, iz, sites.verdict(ix, iz), sites.selected(ix, iz) ? 1 : 0, (int) st[0], st[1], st[2], wet, hmin, hmax);
                }
            }
            // rejilla de muestras cada 20 bloques: C = region city de la climatica, '.' sin region; los demas, letra por bioma
            for (int z = -radius; z < radius; z += step) {
                StringBuilder row = new StringBuilder();
                for (int x = -radius; x < radius; x += step) {
                    if (sites.regionAt(x, z)) {
                        row.append(sites.selected(Math.floorDiv(x, period), Math.floorDiv(z, period)) ? 'S' : 'C');
                        continue;
                    }
                    String name = resolver.getNoiseBiome(x >> 2, 16, z >> 2).unwrapKey().map(k -> k.identifier().getPath()).orElse("?");
                    row.append(glyphs.computeIfAbsent(name, n -> "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".charAt(glyphs.size() % 62)));
                }
                grid.println(row);
            }
            glyphs.forEach((n, c) -> System.out.println("MAPLEGEND " + seed + " " + c + "=" + n));
        }
    }

    /** Alturas del suelo del margen generando los chunks de la celda en un orden u otro (tiene que salir lo mismo). */
    java.util.Map<Long, Integer> skirtHeights(int ix, int iz, boolean reversed) {
        int r = config.mesaRange();
        int span = r + 1 + 6;
        for (int k = 0; k < span * span; k++) {
            int i = reversed ? span * span - 1 - k : k;
            level.getChunkSource().getChunk(ix * r - 3 + i % span, iz * r - 3 + i / span, true);
        }
        java.util.Map<Long, Integer> heights = new java.util.HashMap<>();
        int period = config.periodBlocks();
        for (int x = -CitySites.MARGIN; x < period + 16 + CitySites.MARGIN; x++) {
            for (int z = -CitySites.MARGIN; z < period + 16 + CitySites.MARGIN; z++) {
                int wx = ix * period + x;
                int wz = iz * period + z;
                if (sites.role(wx, wz) == CitySites.Role.MARGIN) heights.put(BlockPos.asLong(wx, 0, wz), surface(wx, wz));
            }
        }
        return heights;
    }

    String terrainInfo(int ix, int iz) {
        int period = config.periodBlocks();
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        for (int x = 0; x < period + 16; x += 8) {
            for (int z = 0; z < period + 16; z += 8) {
                int h = natural(ix * period + x, iz * period + z);
                min = Math.min(min, h);
                max = Math.max(max, h);
            }
        }
        int ring = 0;
        int maxDiff = 0;
        for (int x = -CitySites.MARGIN; x < period + 16 + CitySites.MARGIN; x += 8) {
            for (int z : new int[]{-CitySites.MARGIN, period + 16 + CitySites.MARGIN - 1}) {
                maxDiff = Math.max(maxDiff, Math.abs(natural(ix * period + x, iz * period + z) - (config.cityHeight() + 1)));
                maxDiff = Math.max(maxDiff, Math.abs(natural(ix * period + z, iz * period + x) - (config.cityHeight() + 1)));
                ring++;
            }
        }
        return "terreno natural bajo el nucleo " + min + ".." + max + ", mayor desnivel del borde del margen con la calle " + maxDiff;
    }

    private int surface(int x, int z) {
        LevelChunk chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, true);
        int y = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
        while (y > level.getMinY() && isTree(level.getBlockState(pos.setY(y)))) y--; // el suelo, no los árboles
        return y;
    }

    private static boolean isTree(BlockState state) {
        return !Heightmap.Types.OCEAN_FLOOR.isOpaque().test(state) || state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.is(Blocks.MUSHROOM_STEM)
                || state.is(Blocks.RED_MUSHROOM_BLOCK) || state.is(Blocks.BROWN_MUSHROOM_BLOCK) || state.is(Blocks.BEE_NEST) || state.is(Blocks.COCOA) || state.is(Blocks.BAMBOO)
                || StreetTrim.isWildTree(state) && !state.is(Blocks.MUDDY_MANGROVE_ROOTS);
    }

    private boolean isCityColumn(int x, int z) {
        LevelChunk chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, true);
        return chunk.getNoiseBiome(x >> 2, config.cityHeight() >> 2, z >> 2).is(ModBiomes.CITY);
    }

    /** La trampilla pertenece a una cabeza de farola que cae fuera de la zona mirada (se mira entera aparte). */
    private boolean nearHead(BlockPos pos) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (level.getBlockState(pos.relative(d)).is(Blocks.SHROOMLIGHT)) return true;
        }
        return false;
    }

    private String lampProblem(BlockPos head) {
        BlockPos foot = head.below(5);
        if (!level.getBlockState(foot).is(Blocks.SPRUCE_LOG)) return "pie " + level.getBlockState(foot).getBlock();
        if (!level.getBlockState(foot.above()).is(Blocks.STONE_BRICK_WALL)) return "muro " + level.getBlockState(foot.above()).getBlock();
        for (int k = 2; k <= 4; k++) if (!level.getBlockState(foot.above(k)).is(Blocks.SPRUCE_FENCE)) return "valla " + k + " " + level.getBlockState(foot.above(k)).getBlock();
        if (!level.getBlockState(head.above()).is(Blocks.STONE_BRICKS)) return "sombrerete " + level.getBlockState(head.above()).getBlock();
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (!level.getBlockState(head.relative(d)).is(Blocks.MANGROVE_TRAPDOOR)) return "trampilla " + d + " " + level.getBlockState(head.relative(d)).getBlock();
            if (!level.getBlockState(head.relative(d).above()).is(Blocks.STONE_BRICK_STAIRS)) return "escalera " + d + " " + level.getBlockState(head.relative(d).above()).getBlock();
        }
        return null;
    }

    private static void add(Map<String, Integer> counts, Map<String, List<String>> examples, String kind, BlockPos pos) {
        counts.merge(kind, 1, Integer::sum);
        List<String> list = examples.computeIfAbsent(kind, k -> new ArrayList<>());
        if (list.size() < EXAMPLES) list.add(pos.getX() + " " + pos.getY() + " " + pos.getZ());
    }
}
