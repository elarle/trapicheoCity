package com.trapicheocity.worldgen.city.building;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** Las tablas de botín de los cofres (en 26.x el campo de las funciones de una entrada es "modifier", no "functions"). */
class LootTablesTest {

    private static JsonObject load(String name) throws IOException {
        try (var in = LootTablesTest.class.getResourceAsStream("/data/trapicheocity/loot_table/chests/" + name + ".json")) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void entriesUseModifierNotFunctions() throws IOException {
        for (String name : new String[]{"piso", "tienda", "armeria"}) {
            JsonObject table = load(name);
            JsonArray pools = table.getAsJsonArray("pools");
            assertTrue(pools.size() > 0, name);
            for (JsonElement pool : pools) {
                assertFalse(pool.getAsJsonObject().has("functions"), name + ": pool con functions");
                for (JsonElement entry : pool.getAsJsonObject().getAsJsonArray("entries")) {
                    assertFalse(entry.getAsJsonObject().has("functions"), name + ": entrada con functions (se ignora)");
                }
            }
        }
    }
}
