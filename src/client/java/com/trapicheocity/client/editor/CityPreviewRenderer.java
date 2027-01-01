package com.trapicheocity.client.editor;

import com.trapicheocity.worldgen.city.ChunkOrientation;
import com.trapicheocity.worldgen.city.CityConfig;
import com.trapicheocity.worldgen.city.CityLayout;
import com.trapicheocity.worldgen.city.RulePlacementResolver;
import com.trapicheocity.worldgen.city.asset.AssetPlacement;
import com.trapicheocity.worldgen.city.building.BuildingPiecePlacement;
import com.trapicheocity.worldgen.city.building.BuildingPlacement;
import com.trapicheocity.worldgen.city.building.BuildingResolver;
import com.trapicheocity.worldgen.city.config.ChunkTypeId;
import com.trapicheocity.worldgen.city.config.CityEditorConfig;
import com.trapicheocity.worldgen.city.config.PlacementRule;
import com.trapicheocity.worldgen.city.config.RuleMode;
import com.trapicheocity.worldgen.city.config.StructureDef;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.extract.TransientBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Client-side ghost preview for the selected editor rule.
 *
 * Loads real structure templates and queues every template block as a transient block
 * (rendered with full block models by the vanilla renderer). Placement math is shared
 * with server world generation through {@link RulePlacementResolver} and
 * {@link BuildingResolver}.
 */
public final class CityPreviewRenderer {
    private static final int PREVIEW_RADIUS = 6;
    private static final int MAX_PREVIEW_BLOCKS = 8000;
    private static final double TRANSIENT_TTL_SECONDS = 0.8;
    private static final Map<Identifier, TemplateResult> TEMPLATE_CACHE = new HashMap<>();
    private static final Field PALETTES_FIELD = findPalettesField();

    private static Field findPalettesField() {
        try {
            Field field = StructureTemplate.class.getDeclaredField("palettes");
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static boolean registered;

    private CityPreviewRenderer() {}

    public static void register() {
        if (registered) return;
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick(client));
    }

    /** Forces templates to be reloaded next time the preview is turned on. */
    public static void clearTemplateCache() {
        TEMPLATE_CACHE.clear();
    }

    private static void tick(Minecraft client) {
        PlacementRule rule = CityEditorState.previewRule;
        ChunkTypeId type = CityEditorState.previewChunkType;
        ClientLevel level = client.level;
        if (rule == null || type == null || level == null || client.player == null) return;
        if (!rule.enabled()) {
            error("rule '" + rule.id() + "' is disabled");
            return;
        }

        // Re-queue often enough to keep transient preview blocks alive, but not every frame.
        if (client.player.tickCount % 4 != 0) return;

        CityConfig config = CityConfig.defaults();
        CityLayout layout = new CityLayout(config);
        BlockPos playerPos = client.player.blockPosition();
        int pcx = playerPos.getX() >> 4;
        int pcz = playerPos.getZ() >> 4;

        if (rule.mode() == RuleMode.BUILDING_MESA) {
            renderBuildingPreview(client, level, rule, config, layout, pcx, pcz);
        } else {
            renderChunkPreview(client, level, rule, type, config, layout, pcx, pcz);
        }
    }

    private static void renderChunkPreview(Minecraft client, ClientLevel level, PlacementRule rule,
                                           ChunkTypeId type, CityConfig config, CityLayout layout,
                                           int pcx, int pcz) {
        StructureDef def = CityEditorState.config.structuresById().get(rule.structureId());
        if (def == null) {
            error("unknown structure '" + rule.structureId() + "'");
            return;
        }
        if (!def.enabled()) {
            error("structure '" + def.id() + "' is disabled");
            return;
        }
        TemplateResult templateResult = templateFor(client, level, def.templateId());
        if (templateResult.template() == null) {
            error(templateResult.error());
            return;
        }
        StructureTemplate template = templateResult.template();

        List<ChunkPosDistance> chunks = new ArrayList<>();
        for (int cx = pcx - PREVIEW_RADIUS; cx <= pcx + PREVIEW_RADIUS; cx++) {
            for (int cz = pcz - PREVIEW_RADIUS; cz <= pcz + PREVIEW_RADIUS; cz++) {
                if (classify(layout, cx, cz) != type) continue;
                long dx = cx - pcx;
                long dz = cz - pcz;
                chunks.add(new ChunkPosDistance(cx, cz, dx * dx + dz * dz));
            }
        }
        if (chunks.isEmpty()) {
            CityEditorState.previewInfo = "no " + typeLabel(type) + " chunks near player";
            return;
        }
        chunks.sort(Comparator.comparingLong(ChunkPosDistance::distSq));

        long nowNs = System.nanoTime();
        int renderedBlocks = 0;
        int renderedChunks = 0;
        int emptyChunks = 0;
        int unloadedChunks = 0;
        int placementCount = 0;
        boolean capped = false;

        outer:
        for (ChunkPosDistance chunk : chunks) {
            List<AssetPlacement> placements = RulePlacementResolver.resolveChunk(
                    rule, config, CityEditorState.worldSeed, chunk.cx, chunk.cz, type);
            if (placements.isEmpty()) continue;
            if (!level.hasChunk(chunk.cx, chunk.cz)) {
                unloadedChunks++;
                continue;
            }
            ChunkOrientation orientation = orientationFor(layout, chunk.cx, chunk.cz, type);
            boolean chunkRendered = false;
            for (AssetPlacement placement : placements) {
                BlockPos anchor = resolveAnchor(placement, config, layout, orientation, chunk.cx, chunk.cz);
                Direction canonicalFacing = com.trapicheocity.worldgen.city.asset.Facing.resolveCanonical(
                        placement.facing(), placement.v());
                Direction worldFacing = orientation.rotate(canonicalFacing);
                Rotation rotation = rotationFromTo(def.authoredFacing(), worldFacing);
                BlockPos pivot = def.anchor();
                BlockPos origin = anchor.subtract(pivot);
                StructurePlaceSettings settings = new StructurePlaceSettings()
                        .setRotation(rotation)
                        .setRotationPivot(pivot)
                        .setIgnoreEntities(true);

                int[] counts = renderTemplateBlocks(client, level, template, settings, origin,
                        nowNs, renderedBlocks, MAX_PREVIEW_BLOCKS);
                renderedBlocks = counts[0];
                if (counts[1] > 0) {
                    chunkRendered = true;
                    placementCount++;
                }
                if (counts[2] != 0) {
                    capped = true;
                    break outer;
                }
            }
            if (chunkRendered) renderedChunks++;
            else emptyChunks++;
        }

        if (renderedBlocks == 0) {
            String info = "no visible preview blocks (" + emptyChunks + " chunk(s) empty";
            if (unloadedChunks > 0) info += ", " + unloadedChunks + " unloaded";
            if (capped) info += ", block limit";
            CityEditorState.previewInfo = "ERROR: " + info + ")";
            return;
        }
        String info = renderedBlocks + " blocks • " + placementCount + " placement(s) • " + renderedChunks
                + " " + typeLabel(type) + " chunk(s)";
        if (emptyChunks > 0) info += " • " + emptyChunks + " empty";
        if (unloadedChunks > 0) info += " • " + unloadedChunks + " unloaded";
        if (capped) info += " • block limit reached";
        CityEditorState.previewInfo = info;
    }

    private static void renderBuildingPreview(Minecraft client, ClientLevel level, PlacementRule rule,
                                              CityConfig config, CityLayout layout, int pcx, int pcz) {
        if (CityEditorState.config.buildingKitsById().get(rule.structureId()) == null) {
            error("unknown building kit '" + rule.structureId() + "'");
            return;
        }
        CityEditorConfig filtered = new CityEditorConfig(
                CityEditorState.config.schemaVersion(),
                CityEditorState.config.structures(),
                List.of(rule),
                CityEditorState.config.buildingKits());
        com.trapicheocity.worldgen.city.building.TemplateSizeLookup sizes = id -> {
            TemplateResult result = templateFor(client, level, id);
            return result.template() == null ? null : result.template().getSize();
        };

        int range = config.mesaRange();
        int periodX = Math.floorDiv(pcx, range);
        int periodZ = Math.floorDiv(pcz, range);
        List<MesaPos> mesas = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int startChunkX = (periodX + dx) * range + 1;
                int startChunkZ = (periodZ + dz) * range + 1;
                int centerChunkX = startChunkX + (range - 2) / 2;
                int centerChunkZ = startChunkZ + (range - 2) / 2;
                long ddx = centerChunkX - pcx;
                long ddz = centerChunkZ - pcz;
                if (Math.abs(ddx) > PREVIEW_RADIUS + 2 || Math.abs(ddz) > PREVIEW_RADIUS + 2) continue;
                mesas.add(new MesaPos(startChunkX, startChunkZ, ddx * ddx + ddz * ddz));
            }
        }
        mesas.sort(Comparator.comparingLong(MesaPos::distSq));

        long nowNs = System.nanoTime();
        int renderedBlocks = 0;
        int buildingCount = 0;
        int emptyMesas = 0;
        boolean capped = false;

        outer:
        for (MesaPos mesa : mesas) {
            List<BuildingPlacement> buildings = BuildingResolver.resolveMesa(
                    filtered, config, CityEditorState.worldSeed, mesa.startChunkX, mesa.startChunkZ, sizes);
            if (buildings.isEmpty()) {
                emptyMesas++;
                continue;
            }
            for (BuildingPlacement building : buildings) {
                boolean anyBlock = false;
                for (BuildingPiecePlacement piece : building.pieces()) {
                    TemplateResult result = templateFor(client, level, piece.templateId());
                    if (result.template() == null) {
                        error(result.error());
                        return;
                    }
                    StructureTemplate template = result.template();
                    Vec3i size = template.getSize();
                    if (size.getX() <= 0 || size.getY() <= 0 || size.getZ() <= 0) continue;
                    BlockPos pivot = new BlockPos(size.getX() / 2, 0, size.getZ() / 2);
                    BlockPos origin = new BlockPos(
                            building.centerX() - pivot.getX(),
                            building.baseY() + piece.yOffset(),
                            building.centerZ() - pivot.getZ());
                    StructurePlaceSettings settings = new StructurePlaceSettings()
                            .setRotation(rotationFromTo(Direction.NORTH, building.facing()))
                            .setRotationPivot(pivot)
                            .setIgnoreEntities(true);
                    int[] counts = renderTemplateBlocks(client, level, template, settings, origin,
                            nowNs, renderedBlocks, MAX_PREVIEW_BLOCKS);
                    renderedBlocks = counts[0];
                    if (counts[1] > 0) anyBlock = true;
                    if (counts[2] != 0) {
                        capped = true;
                        break outer;
                    }
                }
                if (anyBlock) buildingCount++;
            }
        }

        if (renderedBlocks == 0) {
            CityEditorState.previewInfo = "ERROR: no buildings on nearby mesas"
                    + (emptyMesas > 0 ? " (" + emptyMesas + " mesa(s) empty)" : "");
            return;
        }
        String info = renderedBlocks + " blocks • " + buildingCount + " building(s) • "
                + (rule.minBuildings() == rule.maxBuildings() ? rule.minBuildings()
                : rule.minBuildings() + "-" + rule.maxBuildings()) + "/mesa • floors "
                + (rule.minFloors() == rule.maxFloors() ? rule.minFloors()
                : rule.minFloors() + "-" + rule.maxFloors());
        if (capped) info += " • block limit reached";
        CityEditorState.previewInfo = info;
    }

    /** Returns {newRenderedBlocks, blocksAddedHere, cappedFlag}. */
    private static int[] renderTemplateBlocks(Minecraft client, ClientLevel level, StructureTemplate template,
                                              StructurePlaceSettings settings, BlockPos origin,
                                              long nowNs, int renderedBlocks, int maxBlocks) {
        if (PALETTES_FIELD == null) return new int[]{renderedBlocks, 0, 0};
        int added = 0;
        for (StructureBlockInfo info : templateBlocks(template, settings, origin)) {
            BlockState state = info.state();
            if (state.isAir()) continue;
            if (state.getBlock() == Blocks.STRUCTURE_BLOCK
                    || state.getBlock() == Blocks.STRUCTURE_VOID
                    || state.getBlock() == Blocks.JIGSAW) {
                continue;
            }
            BlockPos pos = info.pos();
            if (pos.getY() < level.getMinY() || pos.getY() > level.getMaxY()) continue;
            if (renderedBlocks >= maxBlocks) {
                return new int[]{renderedBlocks, added, 1};
            }
            client.levelExtractor.queueTransientBlock(
                    new TransientBlock(pos, state, TRANSIENT_TTL_SECONDS, nowNs));
            renderedBlocks++;
            added++;
        }
        return new int[]{renderedBlocks, added, 0};
    }

    private static void error(String message) {
        CityEditorState.previewInfo = "ERROR: " + message;
    }

    @SuppressWarnings("unchecked")
    private static List<StructureBlockInfo> templateBlocks(StructureTemplate template, StructurePlaceSettings settings, BlockPos origin) {
        if (PALETTES_FIELD == null) return List.of();
        try {
            List<StructureTemplate.Palette> palettes = (List<StructureTemplate.Palette>) PALETTES_FIELD.get(template);
            if (palettes == null || palettes.isEmpty()) return List.of();
            StructureTemplate.Palette palette = settings.getRandomPalette(palettes, origin);
            List<StructureBlockInfo> raw = palette.blocks();
            List<StructureBlockInfo> out = new ArrayList<>(raw.size());
            for (StructureBlockInfo info : raw) {
                BlockPos pos = StructureTemplate.calculateRelativePosition(settings, info.pos()).offset(origin);
                BlockState state = info.state().rotate(settings.getRotation());
                out.add(new StructureBlockInfo(pos, state, info.nbt()));
            }
            return out;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return List.of();
        }
    }

    private static TemplateResult templateFor(Minecraft client, ClientLevel level, Identifier templateId) {
        TemplateResult cached = TEMPLATE_CACHE.get(templateId);
        if (cached != null) return cached;
        TemplateResult result = loadTemplate(client, level, templateId);
        TEMPLATE_CACHE.put(templateId, result);
        return result;
    }

    private static TemplateResult loadTemplate(Minecraft client, ClientLevel level, Identifier templateId) {
        // Integrated server can resolve templates from data packs / world saves.
        if (client.hasSingleplayerServer()) {
            try {
                var server = client.getSingleplayerServer();
                if (server != null) {
                    Optional<StructureTemplate> fromServer = server.getStructureTemplateManager().get(templateId);
                    if (fromServer.isPresent()) {
                        return new TemplateResult(fromServer.get(), null);
                    }
                }
            } catch (Throwable ignored) {
                // Fall through to client-side loading.
            }
        }

        // Client resource manager only indexes assets/, while structure templates live in data/.
        // Read the mod's own data file from the classpath first (works in singleplayer and on servers).
        String resourcePath = "data/" + templateId.getNamespace() + "/structure/" + templateId.getPath() + ".nbt";
        InputStream stream = CityPreviewRenderer.class.getClassLoader().getResourceAsStream(resourcePath);
        if (stream == null) {
            Identifier resourceId = Identifier.fromNamespaceAndPath(
                    templateId.getNamespace(), "structure/" + templateId.getPath() + ".nbt");
            Optional<Resource> resource = client.getResourceManager().getResource(resourceId);
            if (resource.isPresent()) {
                try {
                    stream = resource.get().open();
                } catch (Exception e) {
                    return templateError("template could not be opened: " + templateId
                            + " (" + e.getClass().getSimpleName() + ")");
                }
            }
        }
        if (stream == null) {
            return templateError("template file not found: " + resourcePath);
        }
        try (InputStream in = stream) {
            CompoundTag tag = NbtIo.readCompressed(in, NbtAccounter.create(16L * 1024 * 1024));
            StructureTemplate template = new StructureTemplate();
            template.load(level.registryAccess().lookupOrThrow(Registries.BLOCK), tag);
            if (PALETTES_FIELD == null) {
                return templateError("template palette reader unavailable");
            }
            return new TemplateResult(template, null);
        } catch (Exception e) {
            String detail = e.getMessage() != null ? ": " + e.getMessage() : " (" + e.getClass().getSimpleName() + ")";
            return templateError("template parse failed: " + templateId + detail);
        }
    }

    private static TemplateResult templateError(String message) {
        return new TemplateResult(null, message);
    }

    private static ChunkTypeId classify(CityLayout layout, int cx, int cz) {
        if (layout.chunkEsInterseccion(cx, cz)) return ChunkTypeId.INTERSECTION;
        if (layout.chunkEsCalleX(cx, cz) || layout.chunkEsCalleZ(cx, cz)) return ChunkTypeId.STREET;
        return ChunkTypeId.MESA;
    }

    private static ChunkOrientation orientationFor(CityLayout layout, int cx, int cz, ChunkTypeId type) {
        if (layout.chunkEsCalleZ(cx, cz)) return ChunkOrientation.SOUTH;
        return ChunkOrientation.EAST;
    }

    private static BlockPos resolveAnchor(AssetPlacement placement, CityConfig config, CityLayout layout,
                                          ChunkOrientation orientation, int cx, int cz) {
        int localX = orientation.toLocalX(placement.u(), placement.v());
        int localZ = orientation.toLocalZ(placement.u(), placement.v());
        int worldX = (cx << 4) + localX;
        int worldZ = (cz << 4) + localZ;
        int y = switch (placement.heightReference()) {
            case ABSOLUTE -> placement.y();
            case CHUNK_BASE -> config.cityHeight() + placement.y();
            case GROUND -> layout.groundFreeY(worldX, worldZ) + placement.y();
        };
        return new BlockPos(worldX, y, worldZ);
    }

    private static Rotation rotationFromTo(Direction authored, Direction target) {
        if (authored == target) return Rotation.NONE;
        if (authored == target.getClockWise()) return Rotation.CLOCKWISE_90;
        if (authored == target.getOpposite()) return Rotation.CLOCKWISE_180;
        if (authored == target.getCounterClockWise()) return Rotation.COUNTERCLOCKWISE_90;
        return Rotation.NONE;
    }

    private static String typeLabel(ChunkTypeId type) {
        return type.name().toLowerCase(Locale.ROOT);
    }

    private record TemplateResult(StructureTemplate template, String error) {}
    private record ChunkPosDistance(int cx, int cz, long distSq) {}
    private record MesaPos(int startChunkX, int startChunkZ, long distSq) {}
}
