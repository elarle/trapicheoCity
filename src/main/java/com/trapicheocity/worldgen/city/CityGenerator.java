package com.trapicheocity.worldgen.city;

import com.trapicheocity.worldgen.city.asset.AssetCatalog;
import com.trapicheocity.worldgen.city.asset.AssetPlacer;
import com.trapicheocity.worldgen.city.asset.AssetPlacement;
import com.trapicheocity.worldgen.city.building.BuildingPlacer;
import com.trapicheocity.worldgen.city.building.BuildingPlacement;
import com.trapicheocity.worldgen.city.building.BuildingResolver;
import com.trapicheocity.worldgen.city.building.TemplateSizeLookup;
import com.trapicheocity.worldgen.city.site.CitySites;
import com.trapicheocity.worldgen.city.site.SnapGuard;
import com.trapicheocity.worldgen.city.site.StreetTrim;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.feature.SnowAndFreezeFeature;
import net.minecraft.world.level.WorldGenLevel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Orchestrates terrain and decoration passes; no layout math duplicated here. */
public final class CityGenerator {
    private static final AtomicInteger BASE_CALLS = new AtomicInteger();
    private static final AtomicInteger DECORATION_CALLS = new AtomicInteger();

    // Per-chunk diagnostics (used by dev-server validation).
    private static final boolean TRACK_CHUNKS = true;
    private static final Map<ChunkPos, Counts> COUNTS = new ConcurrentHashMap<>();

    /** Diagnostic counters used by the dev-server validation; safe to read in production. */
    public static int baseCalls() {
        return BASE_CALLS.get();
    }

    public static int decorationCalls() {
        return DECORATION_CALLS.get();
    }

    public static int baseCount(int chunkX, int chunkZ) {
        Counts counts = COUNTS.get(new ChunkPos(chunkX, chunkZ));
        return counts == null ? 0 : counts.base().get();
    }

    public static int decorationCount(int chunkX, int chunkZ) {
        Counts counts = COUNTS.get(new ChunkPos(chunkX, chunkZ));
        return counts == null ? 0 : counts.decoration().get();
    }

    private static Counts countsFor(ChunkPos pos) {
        return COUNTS.computeIfAbsent(pos, ignored -> new Counts(new AtomicInteger(), new AtomicInteger()));
    }

    private record Counts(AtomicInteger base, AtomicInteger decoration) {}
    private final CityConfig config;
    private final CityLayout layout;
    private final CityBiomeMask biomeMask;

    public CityGenerator() {
        this(CityConfig.defaults());
    }

    public CityGenerator(CityConfig config) {
        this.config = config;
        this.layout = new CityLayout(config);
        this.biomeMask = new CityBiomeMask(config);
    }

    private com.trapicheocity.worldgen.city.config.CityEditorConfig activeConfig() {
        return com.trapicheocity.worldgen.city.config.CityConfigManager.snapshot();
    }

    public CityConfig config() {
        return config;
    }

    public ChunkPlan classify(int chunkX, int chunkZ) {
        return classifyFromLayout(chunkX, chunkZ, new CityChunkTypes(config, activeConfig()));
    }

    private ChunkPlan classifyFromLayout(int chunkX, int chunkZ, CityChunkTypes types) {
        if (layout.chunkEsInterseccion(chunkX, chunkZ)) {
            return new ChunkPlan(types.intersection(), ChunkOrientation.EAST);
        }
        if (layout.chunkEsCalleX(chunkX, chunkZ)) {
            return new ChunkPlan(types.street(), ChunkOrientation.EAST);
        }
        if (layout.chunkEsCalleZ(chunkX, chunkZ)) {
            return new ChunkPlan(types.street(), ChunkOrientation.SOUTH);
        }
        return new ChunkPlan(types.mesa(), ChunkOrientation.EAST);
    }

    public void generateBase(ChunkAccess chunk, BiomeSource source,
            RandomState randomState) {
        var sites = SnapGuard.sites(source, randomState);
        if (sites.role(chunk.getPos().getMinBlockX() + 8, chunk.getPos().getMinBlockZ() + 8) != CitySites.Role.CORE) return;
        BASE_CALLS.incrementAndGet();
        if (TRACK_CHUNKS) countsFor(chunk.getPos()).base().incrementAndGet();
        CityChunkTypes types = new CityChunkTypes(config, activeConfig());
        ChunkPlan plan = classifyFromLayout(chunk.getPos().x(), chunk.getPos().z(), types);
        plan.type().baseGenerator().generate(new TerrainContext(chunk, plan, config, layout, biomeMask));
    }

    public void decorate(WorldGenLevel level, ChunkAccess chunk, ChunkGenerator generator) {
        var sites = SnapGuard.sites(generator.getBiomeSource(), level.getLevel().getChunkSource().randomState());
        CitySites.Role role = sites.role(chunk.getPos().getMinBlockX() + 8, chunk.getPos().getMinBlockZ() + 8);
        if (role == CitySites.Role.MARGIN) {
            // La nieve y el hielo se deciden por el bioma de la esquina del chunk: si esa esquina cae en la franja city, el chunk entero
            // se quedaba sin nevar (una tira recta al este y al sur de la ciudad). Cada columna mira luego su propio bioma.
            new SnowAndFreezeFeature().place(level, generator, level.getRandom(), chunk.getPos().getWorldPosition());
            StreetTrim.trim(level, chunk.getPos(), sites, config.cityHeight());
        }
        if (role != CitySites.Role.CORE) return;
        DECORATION_CALLS.incrementAndGet();
        if (TRACK_CHUNKS) countsFor(chunk.getPos()).decoration().incrementAndGet();
        int chunkX = chunk.getPos().x();
        int chunkZ = chunk.getPos().z();
        var editorConfig = activeConfig();
        CityChunkTypes types = new CityChunkTypes(config, editorConfig);
        AssetPlacer assetPlacer = new AssetPlacer(new com.trapicheocity.worldgen.city.config.CityAssetCatalog(editorConfig));
        ChunkPlan plan = classifyFromLayout(chunkX, chunkZ, types);
        ScatterContext scatter = new ScatterContext(chunkX, chunkZ, plan, config, layout, level.getSeed());
        DecorationContext ctx = new DecorationContext(level, chunk, scatter, biomeMask);

        List<AssetPlacement> placements = new ArrayList<>();
        record Pending(String scatterId, AssetPlacement placement) {}
        List<Pending> pending = new ArrayList<>();
        for (var scatterStrategy : plan.type().assetScatters()) {
            for (AssetPlacement placement : scatterStrategy.scatter(scatter)) {
                pending.add(new Pending(scatterStrategy.id(), placement));
            }
        }
        // Overlaps are intentional: every requested placement is rendered, even when templates
        // intersect each other or extend past the owner chunk.
        for (Pending pendingPlacement : pending) {
            assetPlacer.place(ctx, pendingPlacement.placement(), pendingPlacement.scatterId());
        }

        // Stacked buildings are resolved once per complete mesa, but each chunk writes only its slice.
        if (BuildingResolver.isMesaChunk(chunkX, chunkZ, config)) {
            var manager = level.getLevel().getStructureTemplateManager();
            TemplateSizeLookup sizes = id -> manager.get(id).map(t -> (Vec3i) t.getSize()).orElse(null);
            int mesaStartX = BuildingResolver.mesaStartChunk(chunkX, config.mesaRange());
            int mesaStartZ = BuildingResolver.mesaStartChunk(chunkZ, config.mesaRange());
            List<BuildingPlacement> buildings = BuildingResolver.resolveMesa(
                    editorConfig, config, level.getSeed(), mesaStartX, mesaStartZ, sizes);
            for (BuildingPlacement building : buildings) {
                BuildingPlacer.placeClipped(ctx, building, "building:" + building.ruleId());
            }
        }
        for (var decorator : plan.type().decorators()) {
            decorator.decorate(ctx, assetPlacer);
        }
    }
}
