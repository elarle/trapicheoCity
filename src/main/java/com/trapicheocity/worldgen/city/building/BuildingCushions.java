package com.trapicheocity.worldgen.city.building;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.Cushion;
import net.minecraft.world.item.DyeColor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Cojines de las piezas de edificio. En la 26.3 el cojín no es un bloque sino una entidad ({@link Cushion}), así que no cabe
 * en la paleta de la plantilla: sus posiciones (x, y decimal, z, color, hacia dónde mira) están en
 * {@code data/trapicheocity/city/chunks/cushions.json} (generado por tools/city_chunks), indexadas por plantilla y en
 * coordenadas de la plantilla antes de girar. Se ponen en asientos de sofá y sillas, cabeceros, bajo las ventanas y en
 * algunos mostradores. No tienen colisión: no estorban a los aldeanos.
 */
public final class BuildingCushions {
    private static final String RESOURCE = "/data/trapicheocity/city/chunks/cushions.json";
    private static final Map<String, List<Cell>> ENTRIES = load();

    private record Cell(int x, double y, int z, DyeColor color, Direction facing) {}

    private BuildingCushions() {}

    private static Map<String, List<Cell>> load() {
        Map<String, List<Cell>> map = new HashMap<>();
        try (InputStream in = BuildingCushions.class.getResourceAsStream(RESOURCE)) {
            if (in == null) return map;
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                List<Cell> cells = new ArrayList<>();
                for (JsonElement c : e.getValue().getAsJsonObject().getAsJsonArray("cells")) {
                    JsonArray a = c.getAsJsonArray();
                    DyeColor color = DyeColor.byName(a.get(3).getAsString(), null);
                    Direction facing = Direction.byName(a.get(4).getAsString());
                    if (color == null || facing == null) {
                        throw new IllegalStateException("Bad cushion in " + RESOURCE + ": " + c);
                    }
                    cells.add(new Cell(a.get(0).getAsInt(), a.get(1).getAsDouble(), a.get(2).getAsInt(), color, facing));
                }
                map.put(e.getKey(), List.copyOf(cells));
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot read " + RESOURCE, ex);
        }
        return Map.copyOf(map);
    }

    /** Pone, dentro del chunk actual, los cojines de la plantilla (giros incluidos). Devuelve cuántos puso. */
    public static int spawn(WorldGenLevel level, Identifier templateId, StructurePlaceSettings settings, BlockPos origin,
                            BoundingBox chunk) {
        List<Cell> cells = ENTRIES.get(templateId.getPath());
        if (cells == null) return 0;
        int placed = 0;
        for (Cell cell : cells) {
            BlockPos pos = StructureTemplate.calculateRelativePosition(settings, new BlockPos(cell.x(), (int) Math.floor(cell.y()), cell.z()))
                    .offset(origin);
            if (!chunk.isInside(pos)) continue;
            Cushion cushion = EntityTypes.CUSHION.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
            if (cushion == null) continue;
            cushion.setColor(cell.color());
            float yaw = settings.getRotation().rotate(cell.facing()).toYRot();
            cushion.snapTo(pos.getX() + 0.5, origin.getY() + cell.y(), pos.getZ() + 0.5, yaw, 0.0F);
            level.addFreshEntity(cushion);
            placed++;
        }
        return placed;
    }
}
