package com.trapicheocity.client.editor;

import com.trapicheocity.worldgen.city.ChunkOrientation;
import com.trapicheocity.worldgen.city.CityConfig;
import com.trapicheocity.worldgen.city.CityLayout;
import com.trapicheocity.worldgen.city.asset.Facing;
import com.trapicheocity.worldgen.city.asset.HeightReference;
import com.trapicheocity.worldgen.city.config.ChunkTypeId;
import com.trapicheocity.worldgen.city.config.PlacementRule;
import com.trapicheocity.worldgen.city.config.StructureDef;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.extract.TransientBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Client-side ghost preview for the selected editor rule.
 *
 * Loads the real structure template and queues every template block as a transient block
 * (rendered with full block models by the vanilla renderer) on every loaded chunk whose
 * type matches the preview target. Placement math mirrors AssetPlacer exactly.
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

        // Re-queue often enough to keep transient preview blocks alive, but not every frame.
        if (client.player.tickCount % 4 != 0) return;

        StructureDef def = CityEditorState.config.structuresById().get(rule.structureId());
        if (def == null) {
            error("unknown structure '" + rule.structureId() + "'");
            return;
        }
        if (!def.enabled()) {
            error("structure '" + def.id() + "' is disabled");
            return;
        }

        CityConfig config = CityConfig.defaults();
        CityLayout layout = new CityLayout(config);
        if ((rule.facing() == Facing.INWARDS || rule.facing() == Facing.OUTWARDS)
                && !isEdgeBand(rule.v(), config.aceraWidth())) {
            error(rule.facing().name() + " must be on a sidewalk edge (v < " + config.aceraWidth()
                    + " or v >= " + (16 - config.aceraWidth()) + ")");
            return;
        }

        TemplateResult templateResult = templateFor(client, level, def.templateId());
        if (templateResult.template() == null) {
            error(templateResult.error());
            return;
        }
        StructureTemplate template = templateResult.template();

        BlockPos playerPos = client.player.blockPosition();
        int pcx = playerPos.getX() >> 4;
        int pcz = playerPos.getZ() >> 4;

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
        boolean capped = false;

        outer:
        for (ChunkPosDistance chunk : chunks) {
            if (!level.hasChunk(chunk.cx, chunk.cz)) {
                unloadedChunks++;
                continue;
            }
            ChunkOrientation orientation = orientationFor(layout, chunk.cx, chunk.cz, type);
            BlockPos anchor = resolveAnchor(rule, config, layout, orientation, chunk.cx, chunk.cz);
            Direction canonicalFacing = Facing.resolveCanonical(rule.facing(), rule.v());
            Direction worldFacing = orientation.rotate(canonicalFacing);
            Rotation rotation = rotationFromTo(def.authoredFacing(), worldFacing);
            BlockPos pivot = def.anchor();
            BlockPos origin = anchor.subtract(pivot);
            StructurePlaceSettings settings = new StructurePlaceSettings()
                    .setRotation(rotation)
                    .setRotationPivot(pivot)
                    .setIgnoreEntities(true);

            // Templates may span chunk borders or overlap neighbors freely; never reject a placement
            // just because its bounding box leaves the anchor chunk. Only skip blocks outside world height.
            List<StructureBlockInfo> infos = templateBlocks(template, settings, origin);
            boolean chunkRendered = false;
            for (StructureBlockInfo info : infos) {
                BlockState state = info.state();
                if (state.isAir()) continue;
                if (state.getBlock() == Blocks.STRUCTURE_BLOCK
                        || state.getBlock() == Blocks.STRUCTURE_VOID
                        || state.getBlock() == Blocks.JIGSAW) {
                    continue;
                }
                BlockPos pos = info.pos();
                if (pos.getY() < level.getMinY() || pos.getY() > level.getMaxY()) continue;
                if (renderedBlocks >= MAX_PREVIEW_BLOCKS) {
                    capped = true;
                    break outer;
                }
                client.levelExtractor.queueTransientBlock(new TransientBlock(pos, state, TRANSIENT_TTL_SECONDS, nowNs));
                renderedBlocks++;
                chunkRendered = true;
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
        String info = renderedBlocks + " blocks • " + renderedChunks + " " + typeLabel(type) + " chunk(s)";
        if (emptyChunks > 0) info += " • " + emptyChunks + " empty";
        if (unloadedChunks > 0) info += " • " + unloadedChunks + " unloaded";
        if (capped) info += " • block limit reached";
        CityEditorState.previewInfo = info;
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

    private static BlockPos resolveAnchor(PlacementRule rule, CityConfig config, CityLayout layout,
                                          ChunkOrientation orientation, int cx, int cz) {
        int localX = orientation.toLocalX(rule.u(), rule.v());
        int localZ = orientation.toLocalZ(rule.u(), rule.v());
        int worldX = (cx << 4) + localX;
        int worldZ = (cz << 4) + localZ;
        int y = switch (rule.heightReference()) {
            case ABSOLUTE -> rule.yOffset();
            case CHUNK_BASE -> config.cityHeight() + rule.yOffset();
            case GROUND -> layout.groundFreeY(worldX, worldZ) + rule.yOffset();
        };
        return new BlockPos(worldX, y, worldZ);
    }

    private static boolean isEdgeBand(int v, int sidewalkWidth) {
        return v < sidewalkWidth || v >= 16 - sidewalkWidth;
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
}
