package com.trapicheocity.worldgen.city.building;

import com.trapicheocity.worldgen.city.CityConfig;
import com.trapicheocity.worldgen.city.CityLayout;
import com.trapicheocity.worldgen.city.asset.Facing;
import com.trapicheocity.worldgen.city.asset.ScatterRandom;
import com.trapicheocity.worldgen.city.config.BuildingKitDef;
import com.trapicheocity.worldgen.city.config.BuildingPieceDef;
import com.trapicheocity.worldgen.city.config.CityEditorConfig;
import com.trapicheocity.worldgen.city.config.MesaPlan;
import com.trapicheocity.worldgen.city.config.MesaSlotPlan;
import com.trapicheocity.worldgen.city.config.PieceRole;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Colocación determinista de edificios por slot de mesa (4x4 chunks, 16x16 cada uno).
 * Cada slot usa su regla propia (kit, orientación, pisos min/max). Sin padding/escaleras.
 */
public final class BuildingResolver {
    private BuildingResolver() {}

    /** Mesa start chunk (interior chunk, not road) containing the given chunk. */
    public static int mesaStartChunk(int chunkCoord, int mesaRange) {
        return Math.floorDiv(chunkCoord, mesaRange) * mesaRange + 1;
    }

    public static boolean isMesaChunk(int chunkX, int chunkZ, CityConfig config) {
        int range = config.mesaRange();
        return Math.floorMod(chunkX, range) != 0 && Math.floorMod(chunkZ, range) != 0;
    }

    public static List<BuildingPlacement> resolveMesa(
            CityEditorConfig editorConfig,
            CityConfig cityConfig,
            long worldSeed,
            int mesaStartChunkX,
            int mesaStartChunkZ,
            TemplateSizeLookup sizes
    ) {
        List<BuildingPlacement> result = new ArrayList<>();
        if (editorConfig == null || sizes == null) return result;
        MesaPlan plan = editorConfig.mesaPlan();
        if (plan == null) return result;

        CityLayout layout = new CityLayout(cityConfig);
        for (int slotZ = 0; slotZ < MesaPlan.SIZE; slotZ++) {
            for (int slotX = 0; slotX < MesaPlan.SIZE; slotX++) {
                MesaSlotPlan slot = plan.slot(slotX, slotZ);
                if (slot == null || slot.isEmpty()) continue;
                BuildingKitDef kit = editorConfig.buildingKitsById().get(slot.kitId());
                if (kit == null) continue;

                int centerX = ((mesaStartChunkX + slotX) << 4) + 8;
                int centerZ = ((mesaStartChunkZ + slotZ) << 4) + 8;
                int baseY = layout.groundFreeY(centerX, centerZ);
                Direction facing = resolveFacing(slot.facing());

                long seed = ScatterRandom.mix64(worldSeed
                        ^ ScatterRandom.mix64(0x4D455341L)
                        ^ ScatterRandom.mix64(((long) (mesaStartChunkX + slotX) << 32) ^ ((mesaStartChunkZ + slotZ) & 0xffffffffL)));
                SplittableRandom rng = new SplittableRandom(seed);
                int floors = randomBetween(rng, slot.minFloors(), slot.maxFloors());

                List<BuildingPiecePlacement> pieces = stackPieces(kit, sizes, floors);
                if (pieces.isEmpty()) continue;

                result.add(new BuildingPlacement("mesa_slot_" + slotX + "_" + slotZ, kit.id(), centerX, baseY, centerZ,
                        facing, false, slotZ * MesaPlan.SIZE + slotX, pieces));
            }
        }
        result.sort(Comparator.comparingInt(BuildingPlacement::lotIndex));
        return result;
    }

    private static List<BuildingPiecePlacement> stackPieces(BuildingKitDef kit, TemplateSizeLookup sizes, int floors) {
        List<BuildingPiecePlacement> out = new ArrayList<>();
        BuildingPieceDef bajo = firstCompatible(kit.pieces(PieceRole.BAJO));
        if (bajo == null) return out;
        Vec3i bajoSize = sizes.size(bajo.templateId());
        if (bajoSize == null || bajoSize.getY() <= 0) return out;
        int y = 0;
        out.add(new BuildingPiecePlacement(bajo.templateId(), PieceRole.BAJO, bajo.variantName(), y));
        y += bajoSize.getY();

        BuildingPieceDef medio = firstCompatible(kit.pieces(PieceRole.MEDIO));
        if (medio != null) {
            Vec3i medioSize = sizes.size(medio.templateId());
            if (medioSize != null && medioSize.getY() > 0) {
                for (int i = 0; i < floors; i++) {
                    out.add(new BuildingPiecePlacement(medio.templateId(), PieceRole.MEDIO, medio.variantName(), y));
                    y += medioSize.getY();
                }
            }
        }
        BuildingPieceDef azotea = firstCompatible(kit.pieces(PieceRole.AZOTEA));
        if (azotea != null) {
            Vec3i azSize = sizes.size(azotea.templateId());
            if (azSize != null && azSize.getY() > 0) {
                out.add(new BuildingPiecePlacement(azotea.templateId(), PieceRole.AZOTEA, azotea.variantName(), y));
            }
        }
        return out;
    }

    private static BuildingPieceDef firstCompatible(List<BuildingPieceDef> pieces) {
        if (pieces == null || pieces.isEmpty()) return null;
        for (BuildingPieceDef piece : pieces) {
            if (piece.variantKind().compatibleWith(false)) return piece;
        }
        return pieces.get(0);
    }

    private static int randomBetween(SplittableRandom rng, int min, int max) {
        if (max <= min) return Math.max(0, min);
        return min + rng.nextInt(max - min + 1);
    }

    private static Direction resolveFacing(Facing facing) {
        if (facing == null) return Direction.NORTH;
        return switch (facing) {
            case OUTWARDS, FORWARD -> Direction.EAST;
            case INWARDS, BACKWARD -> Direction.WEST;
            case LEFT -> Direction.NORTH;
            case RIGHT -> Direction.SOUTH;
        };
    }
}
