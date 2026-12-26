package com.trapicheocity.worldgen.city.config;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Discovers structure templates shipped under {@code data/<namespace>/structure/city/}
 * so dropping a new NBT file into that folder makes it selectable in the editor
 * without a manual registration command.
 *
 * Templates under {@code city/pisos/} are not standalone assets: they are grouped into
 * building kits (family + role bajo/medio/azotea + variant).
 */
public final class StructureDiscovery {
    private static final String NAMESPACE = "trapicheocity";
    private static final String CITY_PREFIX = "city/";
    private static final String PISOS_PREFIX = "city/pisos/";

    private StructureDiscovery() {}

    /**
     * Returns {@code config} unchanged when no new templates were found, otherwise a copy
     * with discovered structures/building kits merged in.
     */
    public static CityEditorConfig merge(ServerLevel level, CityEditorConfig config) {
        if (config == null) config = CityEditorConfig.defaults();
        List<Identifier> templates;
        try {
            try (Stream<Identifier> stream = level.getServer().getStructureTemplateManager().listTemplates()) {
                templates = stream
                        .filter(id -> NAMESPACE.equals(id.getNamespace()))
                        .filter(id -> id.getPath().startsWith(CITY_PREFIX))
                        .sorted(Comparator.comparing(Identifier::toString))
                        .toList();
            }
        } catch (RuntimeException e) {
            return config;
        }
        if (templates.isEmpty()) return config;

        Map<String, StructureDef> byId = new LinkedHashMap<>();
        for (StructureDef def : config.structures()) {
            if (def.templateId().getPath().startsWith(PISOS_PREFIX)) continue; // legacy: pieces are kit parts now
            byId.put(def.id(), def);
        }
        Map<String, List<BuildingPieceDef>> kitPieces = new LinkedHashMap<>();
        for (Identifier templateId : templates) {
            String path = templateId.getPath();
            if (path.startsWith(PISOS_PREFIX)) {
                ParsedPiece parsed = parsePiece(path.substring(PISOS_PREFIX.length()));
                if (parsed != null) {
                    kitPieces.computeIfAbsent(parsed.family(), ignored -> new ArrayList<>())
                            .add(new BuildingPieceDef(templateId, parsed.role(), parsed.kind(), parsed.variant()));
                }
                continue;
            }
            if (!path.startsWith(CITY_PREFIX)) continue;
            String relativePath = path.substring(CITY_PREFIX.length());
            String id = relativePath.substring(relativePath.lastIndexOf('/') + 1);
            if (id.isEmpty()) continue;
            if (byId.containsKey(id)) {
                // Keep explicit definitions/defaults; only fall back to the full path for duplicate filenames.
                StructureDef existing = byId.get(id);
                if (existing.templateId().equals(templateId)) continue;
                id = relativePath.replace('/', '_');
                if (byId.containsKey(id)) continue;
            }
            byId.put(id, new StructureDef(id, templateId, BlockPos.ZERO, Direction.NORTH, true));
        }

        List<BuildingKitDef> kits = new ArrayList<>();
        for (Map.Entry<String, List<BuildingPieceDef>> entry : kitPieces.entrySet()) {
            List<BuildingPieceDef> pieces = new ArrayList<>(entry.getValue());
            pieces.sort(Comparator.comparingInt((BuildingPieceDef p) -> p.role().ordinal())
                    .thenComparing(p -> p.templateId().toString()));
            kits.add(new BuildingKitDef(entry.getKey(), pieces));
        }

        boolean structuresChanged = byId.size() != config.structures().size();
        if (!structuresChanged) {
            for (int i = 0; i < config.structures().size(); i++) {
                StructureDef existing = config.structures().get(i);
                if (!byId.get(existing.id()).templateId().equals(existing.templateId())) {
                    structuresChanged = true;
                    break;
                }
            }
        }
        boolean kitsChanged = !kits.equals(config.buildingKits());
        if (!structuresChanged && !kitsChanged) return config;

        List<StructureDef> structures = new ArrayList<>(byId.values());
        return new CityEditorConfig(config.schemaVersion(), structures, config.rules(), kits, config.mesaPlan());
    }

    private record ParsedPiece(String family, PieceRole role, VariantKind kind, String variant) {}

    private static ParsedPiece parsePiece(String relativePath) {
        String withoutExt = relativePath.toLowerCase(Locale.ROOT);
        int dot = withoutExt.lastIndexOf('.');
        if (dot >= 0) withoutExt = withoutExt.substring(0, dot);
        String[] segments = withoutExt.split("/");
        if (segments.length == 0) return null;

        String last = segments[segments.length - 1];
        String[] tokens = last.split("_");

        // Flat naming: <family>_<role>[_<variant>].nbt  (e.g. edificio_1_bajo.nbt)
        for (int t = tokens.length - 1; t >= 0; t--) {
            PieceRole role = roleOf(tokens[t]);
            if (role == null) continue;
            if (segments.length > 1) {
                // Nested: <family>/<role>/<variant>.nbt (role folder).
                int roleSegment = -1;
                for (int i = 0; i < segments.length - 1; i++) {
                    if (roleOf(segments[i]) == role) {
                        roleSegment = i;
                        break;
                    }
                }
                if (roleSegment > 0) {
                    String family = String.join("_", java.util.Arrays.copyOfRange(segments, 0, roleSegment));
                    String variant = String.join("_", java.util.Arrays.copyOfRange(segments, roleSegment + 1, segments.length));
                    if (variant.isBlank()) variant = "default";
                    return new ParsedPiece(family, role, VariantKind.fromVariantName(variant), variant);
                }
            }
            String family = String.join("_", java.util.Arrays.copyOf(tokens, t));
            String variant = String.join("_", java.util.Arrays.copyOfRange(tokens, t + 1, tokens.length));
            if (family.isBlank()) return null;
            if (variant.isBlank()) variant = "default";
            return new ParsedPiece(family, role, VariantKind.fromVariantName(variant), variant);
        }

        // Nested role folder with a filename that did not split flat, e.g. x/bajo/esquina_2.nbt
        for (int i = segments.length - 2; i >= 0; i--) {
            PieceRole role = roleOf(segments[i]);
            if (role == null) continue;
            String family = String.join("_", java.util.Arrays.copyOfRange(segments, 0, i));
            String variant = String.join("_", java.util.Arrays.copyOfRange(segments, i + 1, segments.length));
            if (family.isBlank()) return null;
            return new ParsedPiece(family, role, VariantKind.fromVariantName(variant), variant);
        }
        return null;
    }

    private static PieceRole roleOf(String token) {
        return switch (token) {
            case "bajo" -> PieceRole.BAJO;
            case "medio" -> PieceRole.MEDIO;
            case "azotea" -> PieceRole.AZOTEA;
            default -> null;
        };
    }
}
