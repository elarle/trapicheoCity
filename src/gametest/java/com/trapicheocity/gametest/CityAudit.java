package com.trapicheocity.gametest;

import com.trapicheocity.worldgen.ModBiomes;
import com.trapicheocity.worldgen.city.CityConfig;
import com.trapicheocity.worldgen.city.site.CitySites;
import com.trapicheocity.worldgen.city.site.SnapGuard;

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
                    if (city && state.is(BlockTags.LEAVES) && !state.getValue(LeavesBlock.PERSISTENT)) {
                        add(counts, examples, "vegetacion", pos);
                    }
                    if (city && state.is(BlockTags.LOGS) && !state.is(Blocks.SPRUCE_LOG) && !state.is(Blocks.OAK_LOG)) add(counts, examples, "vegetacion", pos);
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

    private boolean isCoreColumn(int ix, int iz, int x, int z) {
        int period = config.periodBlocks();
        int lx = x - ix * period;
        int lz = z - iz * period;
        return lx >= 0 && lz >= 0 && lx < period + 16 && lz < period + 16;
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
        return chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15);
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
