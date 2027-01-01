package com.trapicheocity.worldgen.city.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Pone al día configuraciones guardadas por versiones anteriores ({@code config/trapicheocity-city.json} o las de cada mundo).
 * Lo guardado manda sobre los valores por defecto, así que sin esto un cambio de las farolas no llegaría a quien ya jugó.
 */
final class CityConfigMigrations {
    /** Farolas retiradas en el esquema 4: lámpara de redstone con sensor, y las de brazos; sus plantillas ya no existen. */
    private static final Set<String> REMOVED_LAMPS = Set.of("lamp", "crossover", "streetlamp_double", "streetlamp_single");

    private CityConfigMigrations() {}

    /** La misma instancia si ya está al día. */
    static CityEditorConfig migrate(CityEditorConfig config) {
        if (config.schemaVersion() >= CityEditorConfig.CURRENT_SCHEMA) return config;

        List<StructureDef> structures = new ArrayList<>();
        structures.add(CityEditorConfig.streetLamp());
        for (StructureDef def : config.structures()) {
            if (!REMOVED_LAMPS.contains(def.id()) && !def.id().equals(CityEditorConfig.streetLamp().id())) structures.add(def);
        }
        List<PlacementRule> rules = new ArrayList<>();
        boolean hadLamps = false;
        for (PlacementRule rule : config.rules()) {
            if (REMOVED_LAMPS.contains(rule.structureId())) {
                hadLamps = true;
            } else {
                rules.add(rule);
            }
        }
        // quien quitó todas las farolas en el editor se queda sin ellas
        if (hadLamps) rules.addAll(0, CityEditorConfig.streetLampRules());
        return new CityEditorConfig(CityEditorConfig.CURRENT_SCHEMA, structures, rules, config.buildingKits(), config.mesaPlan());
    }
}
