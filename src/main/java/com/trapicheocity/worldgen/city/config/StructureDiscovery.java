package com.trapicheocity.worldgen.city.config;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Discovers structure templates shipped under {@code data/<namespace>/structure/city/}
 * so dropping a new NBT file into that folder makes it selectable in the editor
 * without a manual registration command.
 */
public final class StructureDiscovery {
    private static final String NAMESPACE = "trapicheocity";
    private static final String CITY_PREFIX = "city/";

    private StructureDiscovery() {}

    /**
     * Returns {@code config} unchanged when no new templates were found, otherwise a copy
     * with one {@link StructureDef} per discovered template appended.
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

        Map<String, StructureDef> byId = new LinkedHashMap<>(config.structuresById());
        boolean changed = false;
        for (Identifier templateId : templates) {
            String relativePath = templateId.getPath().substring(CITY_PREFIX.length());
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
            changed = true;
        }
        if (!changed) return config;
        List<StructureDef> structures = new ArrayList<>(byId.values());
        return new CityEditorConfig(config.schemaVersion(), structures, config.rules());
    }
}
