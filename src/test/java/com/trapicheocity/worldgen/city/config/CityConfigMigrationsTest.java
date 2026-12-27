package com.trapicheocity.worldgen.city.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.util.List;

/** Una configuración guardada por una versión anterior recibe las farolas nuevas y conserva lo demás. */
class CityConfigMigrationsTest {
    private static final String OLD = """
            {"structures": [
               {"id": "lamp", "template": "trapicheocity:city/lamp"},
               {"id": "bench", "template": "trapicheocity:city/bench"},
               {"id": "crossover", "template": "trapicheocity:city/crossover"}],
             "rules": [
               {"id": "street_lamp_0_0", "chunk_type": "street", "structure": "lamp", "u": 0, "v": 0, "height": "absolute", "y": 69},
               {"id": "mi_banco", "chunk_type": "street", "structure": "bench", "u": 6, "v": 1}]}
            """;

    private static CityEditorConfig decode(String json) {
        return CityEditorConfig.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
    }

    @Test
    void oldLampsAreReplacedAndTheRestIsKept() {
        CityEditorConfig next = CityConfigMigrations.migrate(decode(OLD));
        assertEquals(List.of("streetlamp", "bench"), next.structures().stream().map(StructureDef::id).toList());
        assertEquals(List.of("street_lamp_8_2", "street_lamp_0_13", "mi_banco"), next.rules().stream().map(PlacementRule::id).toList());
        assertTrue(next.rules().stream().allMatch(r -> next.structuresById().containsKey(r.structureId())));
    }

    @Test
    void migratedConfigIsStableAfterSavingAndLoading() {
        CityEditorConfig next = CityConfigMigrations.migrate(decode(OLD));
        String saved = CityEditorConfig.CODEC.encodeStart(JsonOps.INSTANCE, next).getOrThrow().toString();
        CityEditorConfig loaded = decode(saved);
        assertEquals(next, loaded);
        assertSame(loaded, CityConfigMigrations.migrate(loaded));
    }

    @Test
    void removedLampsStayRemoved() {
        CityEditorConfig next = CityConfigMigrations.migrate(decode("{\"structures\": [], \"rules\": []}"));
        assertTrue(next.rules().isEmpty());
    }
}
