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
                // Los cuartos de patio forman un solo dibujo de 32 x 32 (farolas, estanques y bancos cruzan de un cuarto a otro): girarlos
                // por su 'facing' (INWARDS giraba 180 grados los de arriba) rompía las farolas por la mitad.
                Direction facing = slot.kitId().startsWith("patio_") ? Direction.NORTH : resolveFacing(slot.facing(), slotX, slotZ);
                boolean corner = (slotX == 0 || slotX == MesaPlan.SIZE - 1) && (slotZ == 0 || slotZ == MesaPlan.SIZE - 1);

                long seed = ScatterRandom.mix64(worldSeed
                        ^ ScatterRandom.mix64(0x4D455341L)
                        ^ ScatterRandom.mix64(((long) (mesaStartChunkX + slotX) << 32) ^ ((mesaStartChunkZ + slotZ) & 0xffffffffL)));
                SplittableRandom rng = new SplittableRandom(seed);
                int floors = randomBetween(rng, slot.minFloors(), slot.maxFloors());

                List<BuildingPiecePlacement> pieces = stackPieces(kit, sizes, floors, corner, slot.variant(), rng);
                if (pieces.isEmpty()) continue;

                result.add(new BuildingPlacement("mesa_slot_" + slotX + "_" + slotZ, kit.id(), centerX, baseY, centerZ,
                        facing, corner, slotZ * MesaPlan.SIZE + slotX, pieces));
            }
        }
        result.sort(Comparator.comparingInt(BuildingPlacement::lotIndex));
        return result;
    }

    private static List<BuildingPiecePlacement> stackPieces(BuildingKitDef kit, TemplateSizeLookup sizes, int floors,
                                                            boolean corner, String variant, SplittableRandom rng) {
        List<BuildingPiecePlacement> out = new ArrayList<>();
        BuildingPieceDef bajo = pick(kit.pieces(PieceRole.BAJO), corner, variant, rng);
        if (bajo == null) return out;
        Vec3i bajoSize = sizes.size(bajo.templateId());
        if (bajoSize == null || bajoSize.getY() <= 0) return out;
        int y = 0;
        out.add(new BuildingPiecePlacement(bajo.templateId(), PieceRole.BAJO, bajo.variantName(), y));
        y += bajoSize.getY();

        BuildingPieceDef medio = pick(kit.pieces(PieceRole.MEDIO), corner, "", rng);
        if (medio != null) {
            Vec3i medioSize = sizes.size(medio.templateId());
            if (medioSize != null && medioSize.getY() > 0) {
                for (int i = 0; i < floors; i++) {
                    out.add(new BuildingPiecePlacement(medio.templateId(), PieceRole.MEDIO, medio.variantName(), y));
                    y += medioSize.getY();
                }
            }
        }
        BuildingPieceDef azotea = pick(kit.pieces(PieceRole.AZOTEA), corner, "", rng);
        if (azotea != null) {
            Vec3i azSize = sizes.size(azotea.templateId());
            if (azSize != null && azSize.getY() > 0) {
                out.add(new BuildingPiecePlacement(azotea.templateId(), PieceRole.AZOTEA, azotea.variantName(), y));
            }
        }
        return out;
    }

    /** Variantes que solo se usan si el slot las pide por nombre (no salen al azar). */
    private static boolean special(BuildingPieceDef piece) {
        String name = piece.variantName();
        return name.contains("pasaje") || name.contains("armeria") || name.contains("tienda_colmado") || name.contains("tienda_curiosidades");
    }

    /**
     * Elige la variante de una pieza: la forzada por el slot si existe; si no, al azar entre las compatibles con el tipo de
     * lote (esquina o no) que no sean especiales. Sin compatibles, la primera.
     */
    private static BuildingPieceDef pick(List<BuildingPieceDef> pieces, boolean corner, String variant, SplittableRandom rng) {
        if (pieces == null || pieces.isEmpty()) return null;
        if (variant != null && !variant.isBlank()) {
            for (BuildingPieceDef piece : pieces) {
                if (piece.variantName().contains(variant) && piece.variantKind().compatibleWith(corner)) return piece;
            }
        }
        List<BuildingPieceDef> ok = new ArrayList<>();
        for (BuildingPieceDef piece : pieces) {
            if (piece.variantKind().compatibleWith(corner) && !special(piece)) ok.add(piece);
        }
        if (ok.isEmpty()) return pieces.get(0);
        return ok.get(rng.nextInt(ok.size()));
    }

    private static int randomBetween(SplittableRandom rng, int min, int max) {
        if (max <= min) return Math.max(0, min);
        return min + rng.nextInt(max - min + 1);
    }

    /**
     * Hacia dónde mira la fachada del slot. OUTWARDS: hacia fuera de la mesa (los lados norte/sur ganan en las esquinas:
     * NO mira al norte, NE al este, SE al sur, SO al oeste, así el hueco de la escalera de cada esquina queda de frente).
     */
    static Direction resolveFacing(Facing facing, int slotX, int slotZ) {
        if (facing == null) return Direction.NORTH;
        int last = MesaPlan.SIZE - 1;
        Direction outwards;
        if (slotX == 0 && slotZ == 0) outwards = Direction.NORTH;
        else if (slotX == last && slotZ == 0) outwards = Direction.EAST;
        else if (slotX == last && slotZ == last) outwards = Direction.SOUTH;
        else if (slotX == 0 && slotZ == last) outwards = Direction.WEST;
        else if (slotZ == 0) outwards = Direction.NORTH;
        else if (slotZ == last) outwards = Direction.SOUTH;
        else if (slotX == 0) outwards = Direction.WEST;
        else if (slotX == last) outwards = Direction.EAST;
        else outwards = slotZ < MesaPlan.SIZE / 2 ? Direction.NORTH : Direction.SOUTH;
        return switch (facing) {
            case OUTWARDS -> outwards;
            case INWARDS -> outwards.getOpposite();
            case FORWARD -> Direction.EAST;
            case BACKWARD -> Direction.WEST;
            case LEFT -> Direction.NORTH;
            case RIGHT -> Direction.SOUTH;
        };
    }
}
