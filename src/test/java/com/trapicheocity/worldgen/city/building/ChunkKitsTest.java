package com.trapicheocity.worldgen.city.building;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.trapicheocity.TrapicheoCity;
import com.trapicheocity.worldgen.city.CityConfig;
import com.trapicheocity.worldgen.city.asset.Facing;
import com.trapicheocity.worldgen.city.config.BuildingKitDef;
import com.trapicheocity.worldgen.city.config.BuildingPieceDef;
import com.trapicheocity.worldgen.city.config.CityEditorConfig;
import com.trapicheocity.worldgen.city.config.MesaPlan;
import com.trapicheocity.worldgen.city.config.MesaSlotPlan;
import com.trapicheocity.worldgen.city.config.PieceRole;
import com.trapicheocity.worldgen.city.config.StructureDiscovery;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** Kits de edificio por chunk (bajo/medio/azotea), patio interior y plan por defecto de la meseta. */
class ChunkKitsTest {
    private static final Path PISOS = Path.of("src/main/resources/data/trapicheocity/structure/city/pisos");
    private static final Set<String> FAMILIES = Set.of("ladrillo", "arena", "blanco", "gris");

    private static CompoundTag read(String file) throws Exception {
        try (InputStream in = Files.newInputStream(PISOS.resolve(file))) {
            return NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        }
    }

    private static List<String> ours() throws Exception {
        try (Stream<Path> s = Files.list(PISOS)) {
            return s.map(p -> p.getFileName().toString())
                    .filter(f -> f.endsWith(".nbt") && (FAMILIES.contains(f.split("_")[0]) || f.startsWith("patio_")))
                    .sorted().toList();
        }
    }

    /** Los kits que descubre el servidor a partir de los nombres de archivo (misma función privada que usa el editor). */
    private static List<BuildingKitDef> discoverKits() throws Exception {
        Method parse = StructureDiscovery.class.getDeclaredMethod("parsePiece", String.class);
        parse.setAccessible(true);
        Map<String, List<BuildingPieceDef>> kits = new LinkedHashMap<>();
        for (String f : ours()) {
            Object parsed = parse.invoke(null, f);
            assertNotNull(parsed, f);
            var family = (String) accessor(parsed, "family");
            var role = (PieceRole) accessor(parsed, "role");
            var kind = (com.trapicheocity.worldgen.city.config.VariantKind) accessor(parsed, "kind");
            var variant = (String) accessor(parsed, "variant");
            kits.computeIfAbsent(family, k -> new ArrayList<>()).add(new BuildingPieceDef(
                    TrapicheoCity.id("city/pisos/" + f.substring(0, f.length() - 4)), role, kind, variant));
        }
        List<BuildingKitDef> out = new ArrayList<>();
        kits.forEach((id, pieces) -> out.add(new BuildingKitDef(id, pieces)));
        return out;
    }

    private static Object accessor(Object record, String name) throws Exception {
        Method m = record.getClass().getDeclaredMethod(name);
        m.setAccessible(true);
        return m.invoke(record);
    }

    private static TemplateSizeLookup sizes() {
        return id -> {
            try {
                ListTag size = read(id.getPath().substring("city/pisos/".length()) + ".nbt").getListOrEmpty("size");
                return new Vec3i(size.getIntOr(0, 0), size.getIntOr(1, 0), size.getIntOr(2, 0));
            } catch (Exception e) {
                return null;
            }
        };
    }

    @Test
    void everyTemplateIsAFullChunkWide() throws Exception {
        assertTrue(ours().size() >= 70, "plantillas: " + ours().size());
        for (String f : ours()) {
            ListTag size = read(f).getListOrEmpty("size");
            assertEquals(16, size.getIntOr(0, -1), f + " x");
            assertEquals(16, size.getIntOr(2, -1), f + " z");
            int h = size.getIntOr(1, -1);
            if (f.contains("_bajo_") && !f.startsWith("patio_")) assertEquals(8, h, f);
            if (f.contains("_medio_")) assertEquals(8, h, f);
            if (f.contains("_azotea_")) assertEquals(5, h, f);
        }
    }

    @Test
    void everyFamilyHasBajoMedioAzoteaForCornersAndSides() throws Exception {
        Map<String, BuildingKitDef> kits = new LinkedHashMap<>();
        discoverKits().forEach(k -> kits.put(k.id(), k));
        for (String family : FAMILIES) {
            BuildingKitDef kit = kits.get(family);
            assertNotNull(kit, family);
            for (PieceRole role : PieceRole.values()) {
                assertTrue(kit.pieces(role).stream().anyMatch(p -> p.variantKind().compatibleWith(true)), family + " esquina " + role);
                assertTrue(kit.pieces(role).stream().anyMatch(p -> p.variantKind().compatibleWith(false)), family + " lado " + role);
            }
            assertTrue(kit.pieces(PieceRole.BAJO).stream().anyMatch(p -> p.variantName().contains("pasaje")), family + " pasaje");
            assertTrue(kit.pieces(PieceRole.BAJO).stream().anyMatch(p -> p.variantName().contains("armeria")), family + " armeria");
            assertTrue(kit.pieces(PieceRole.BAJO).stream().anyMatch(p -> p.variantName().contains("tienda_colmado")), family + " colmado");
            assertTrue(kit.pieces(PieceRole.BAJO).stream().anyMatch(p -> p.variantName().contains("tienda_curiosidades")), family + " curiosidades");
        }
        for (String q : List.of("patio_nw", "patio_ne", "patio_sw", "patio_se")) {
            BuildingKitDef kit = kits.get(q);
            assertNotNull(kit, q);
            assertEquals(1, kit.pieces().size(), q + " solo la base");
            assertTrue(kit.hasRole(PieceRole.BAJO));
        }
    }

    @Test
    void defaultPlanIsARingOfTwelveBuildingsAroundFourCourtyardQuarters() {
        MesaPlan plan = MesaPlan.defaults();
        int buildings = 0;
        int courtyards = 0;
        int passages = 0;
        int weapons = 0;
        int groceries = 0;
        Set<String> quarters = new HashSet<>();
        for (int sz = 0; sz < MesaPlan.SIZE; sz++) {
            for (int sx = 0; sx < MesaPlan.SIZE; sx++) {
                MesaSlotPlan slot = plan.slot(sx, sz);
                boolean border = sx == 0 || sz == 0 || sx == 3 || sz == 3;
                boolean corner = (sx == 0 || sx == 3) && (sz == 0 || sz == 3);
                if (border) {
                    buildings++;
                    assertTrue(FAMILIES.contains(slot.kitId()), slot.kitId());
                    assertEquals(Facing.OUTWARDS, slot.facing());
                    if (slot.variant().equals("pasaje")) {
                        passages++;
                        assertTrue(!corner, "el pasaje no va en las esquinas");
                    }
                    if (slot.variant().equals("armeria")) weapons++;
                    if (slot.variant().startsWith("tienda_")) {
                        groceries++;
                        assertTrue(!corner, "las tiendas no van en las esquinas");
                    }
                } else {
                    courtyards++;
                    assertTrue(slot.kitId().startsWith("patio_"), slot.kitId());
                    assertEquals(0, slot.maxFloors(), "el patio es solo la base");
                    quarters.add(slot.kitId());
                }
            }
        }
        assertEquals(12, buildings);
        assertEquals(4, courtyards);
        assertEquals(4, quarters.size());
        assertEquals(4, passages);
        assertEquals(1, weapons);
        assertEquals(2, groceries, "dos portales con tiendas de ultramarinos");
    }

    @Test
    void resolvingADefaultMesaStacksEveryBuildingAndOnlyTheBaseOfTheCourtyard() throws Exception {
        CityEditorConfig config = CityEditorConfig.defaults().withBuildingKits(discoverKits());
        for (long seed = 1; seed <= 30; seed++) {
            List<BuildingPlacement> out = BuildingResolver.resolveMesa(config, CityConfig.defaults(), seed * 7919, 1, 1, sizes());
            assertEquals(16, out.size());
            int passages = 0;
            int weapons = 0;
            int groceries = 0;
            for (BuildingPlacement b : out) {
                int sx = b.lotIndex() % 4;
                int sz = b.lotIndex() / 4;
                boolean border = sx == 0 || sz == 0 || sx == 3 || sz == 3;
                boolean corner = (sx == 0 || sx == 3) && (sz == 0 || sz == 3);
                assertEquals(corner, b.cornerLot());
                if (!border) {
                    assertEquals(1, b.pieces().size(), "patio: solo la base");
                    assertEquals(PieceRole.BAJO, b.pieces().get(0).role());
                    continue;
                }
                // bajo + 1..3 medios + azotea, apilados sin huecos
                List<BuildingPiecePlacement> p = b.pieces();
                assertEquals(PieceRole.BAJO, p.get(0).role());
                assertEquals(PieceRole.AZOTEA, p.get(p.size() - 1).role());
                int medios = p.size() - 2;
                assertTrue(medios >= 1 && medios <= 3, "medios: " + medios);
                assertEquals(8 + 8 * medios, p.get(p.size() - 1).yOffset(), "la azotea queda justo encima");
                // la fachada mira hacia fuera de la mesa
                Direction expected = corner
                        ? (sx == 0 && sz == 0 ? Direction.NORTH : sx == 3 && sz == 0 ? Direction.EAST : sx == 3 ? Direction.SOUTH : Direction.WEST)
                        : sz == 0 ? Direction.NORTH : sz == 3 ? Direction.SOUTH : sx == 0 ? Direction.WEST : Direction.EAST;
                assertEquals(expected, b.facing(), "slot " + sx + "," + sz);
                String bajo = p.get(0).templateId().getPath();
                if (corner) assertTrue(bajo.contains("_esquina"), bajo);
                if (bajo.contains("pasaje")) passages++;
                if (bajo.contains("armeria")) weapons++;
                if (bajo.contains("tienda_colmado") || bajo.contains("tienda_curiosidades")) groceries++;
                for (BuildingPiecePlacement piece : p.subList(1, p.size())) {
                    assertEquals(corner, piece.templateId().getPath().contains("_esquina"), piece.templateId().getPath());
                }
            }
            assertEquals(4, passages);
            assertEquals(1, weapons);
            assertEquals(2, groceries);
        }
    }

    /** Fuera de las ciudades solo hay Proveedor de Kush: cada ciudad tiene que traer dos de cada tipo, sea cual sea la semilla. */
    @Test
    void everyCityHasEverySupplierTwice() throws Exception {
        CityEditorConfig config = CityEditorConfig.defaults().withBuildingKits(discoverKits());
        JsonObject root = villagers();
        for (long seed = 1; seed <= 30; seed++) {
            Map<String, Integer> count = new java.util.TreeMap<>();
            for (BuildingPlacement b : BuildingResolver.resolveMesa(config, CityConfig.defaults(), seed * 7919, (int) seed * 5 - 74, 1 - (int) seed * 5, sizes())) {
                for (BuildingPiecePlacement piece : b.pieces()) {
                    JsonObject cells = root.getAsJsonObject(piece.templateId().getPath());
                    if (cells == null) continue;
                    for (JsonElement c : cells.getAsJsonArray("cells")) {
                        JsonArray a = c.getAsJsonArray();
                        if (a.size() < 4) continue;
                        assertEquals(1.0, a.get(4).getAsDouble(), "un oficio no puede faltar por azar");
                        count.merge(BuildingVillagers.candidates(a.get(3).getAsString(), b.turn()).getFirst(), 1, Integer::sum);
                    }
                }
            }
            assertEquals(Map.of("trapicheo:gunsmith", 1, "trapicheo:supplier", 2, "trapicheo:supplier_mushroom", 2,
                    "trapicheo:supplier_nebula", 2, "trapicheo:supplier_prisma", 2, "trapicheo:supplier_tech", 2,
                    "trapicheo:supplier_flavor", 2, "trapicheo:shopkeeper", 3), count, "semilla " + seed);
        }
    }

    private static JsonObject villagers() throws java.io.IOException {
        try (InputStream in = ChunkKitsTest.class.getResourceAsStream("/data/trapicheocity/city/chunks/villagers.json")) {
            assertNotNull(in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void villagerCellsStandOnAFloorWithRoomAboveAndPointToRealTemplates() throws Exception {
        JsonObject root = villagers();
        int weaponsmiths = 0;
        for (var e : root.entrySet()) {
            String file = e.getKey().substring("city/pisos/".length()) + ".nbt";
            CompoundTag tag = read(file);
            Set<String> solid = new HashSet<>();
            ListTag palette = tag.getListOrEmpty("palette");
            for (var bt : tag.getListOrEmpty("blocks")) {
                CompoundTag b = (CompoundTag) bt;
                String id = palette.getCompoundOrEmpty(b.getIntOr("state", -1)).getStringOr("id", "");
                if (id.equals("minecraft:light")) continue; // invisible y sin colisión
                ListTag pos = b.getListOrEmpty("pos");
                solid.add(pos.getIntOr(0, -1) + "," + pos.getIntOr(1, -1) + "," + pos.getIntOr(2, -1));
            }
            JsonArray cells = e.getValue().getAsJsonObject().getAsJsonArray("cells");
            assertTrue(cells.size() > 0, file);
            for (JsonElement c : cells) {
                JsonArray a = c.getAsJsonArray();
                int x = a.get(0).getAsInt(), y = a.get(1).getAsInt(), z = a.get(2).getAsInt();
                assertTrue(solid.contains(x + "," + (y - 1) + "," + z), file + " sin suelo bajo " + x + "," + y + "," + z);
                assertTrue(!solid.contains(x + "," + y + "," + z) && !solid.contains(x + "," + (y + 1) + "," + z),
                        file + " aldeano atrapado en " + x + "," + y + "," + z);
                if (a.size() > 3 && a.get(3).getAsString().startsWith("trapicheo:gunsmith|")) {
                    weaponsmiths++;
                    assertEquals(1.0, a.get(4).getAsDouble(), file + ": la armería no puede quedarse sin tendero");
                }
            }
        }
        assertEquals(4, weaponsmiths, "un armero por familia de edificio");
    }
}
