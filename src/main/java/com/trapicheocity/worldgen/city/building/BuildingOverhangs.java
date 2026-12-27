package com.trapicheocity.worldgen.city.building;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.trapicheocity.worldgen.city.DecorationContext;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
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
 * Bloques de una pieza que vuelan un bloque fuera de su chunk (la mitad exterior de las farolas de la barandilla), que no caben
 * en una plantilla de 16 x 16. Están en {@code data/trapicheocity/city/chunks/overhangs.json} (generado por tools/city_chunks),
 * por plantilla y en sus coordenadas antes de girar. El chunk vecino ya tiene hecho el terreno cuando se decora este.
 */
final class BuildingOverhangs {
    private static final String RESOURCE = "/data/trapicheocity/city/chunks/overhangs.json";
    private static final Map<String, List<Overhang>> ENTRIES = load();

    private record Overhang(BlockPos pos, BlockState state) {}

    private BuildingOverhangs() {}

    private static Map<String, List<Overhang>> load() {
        Map<String, List<Overhang>> map = new HashMap<>();
        try (InputStream in = BuildingOverhangs.class.getResourceAsStream(RESOURCE)) {
            if (in == null) return map;
            var root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                List<Overhang> blocks = new ArrayList<>();
                for (JsonElement b : e.getValue().getAsJsonArray()) {
                    JsonArray a = b.getAsJsonArray();
                    blocks.add(new Overhang(new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()),
                            BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, a.get(3).getAsString(), false).blockState()));
                }
                map.put(e.getKey(), List.copyOf(blocks));
            }
        } catch (IOException | CommandSyntaxException ex) {
            throw new IllegalStateException("Cannot read " + RESOURCE, ex);
        }
        return Map.copyOf(map);
    }

    /** Coloca los voladizos de la plantilla donde haya aire y siga siendo ciudad. */
    static void place(DecorationContext ctx, Identifier templateId, StructurePlaceSettings settings, BlockPos origin) {
        for (Overhang overhang : ENTRIES.getOrDefault(templateId.getPath(), List.of())) {
            BlockPos pos = StructureTemplate.calculateRelativePosition(settings, overhang.pos()).offset(origin);
            if (!ctx.biomeMask().isCity(ctx.chunk(), pos.getX(), pos.getZ()) || !ctx.level().getBlockState(pos).isAir()) continue;
            ctx.level().setBlock(pos, overhang.state().rotate(settings.getRotation()), Block.UPDATE_CLIENTS);
        }
    }
}
