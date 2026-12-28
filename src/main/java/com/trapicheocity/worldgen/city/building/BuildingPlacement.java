package com.trapicheocity.worldgen.city.building;

import com.trapicheocity.worldgen.city.asset.ScatterRandom;
import com.trapicheocity.worldgen.city.config.MesaPlan;
import net.minecraft.core.Direction;

import java.util.List;

/** A complete stacked building anchored at the center of its mesa lot. */
public record BuildingPlacement(
        String ruleId,
        String kitId,
        int centerX,
        int baseY,
        int centerZ,
        Direction facing,
        boolean cornerLot,
        int lotIndex,
        List<BuildingPiecePlacement> pieces
) {
    public BuildingPlacement {
        pieces = List.copyOf(pieces);
        if (facing == null) facing = Direction.NORTH;
    }

    /**
     * Turno del edificio en el anillo de su meseta: los 12 edificios del borde llevan números seguidos, empezando cada meseta por
     * uno distinto. Repartir una lista por turnos garantiza que en cada ciudad salgan todos sus elementos (con 6, dos de cada).
     *
     * @return el turno (0 o más)
     */
    public int turn() {
        int slotX = lotIndex % MesaPlan.SIZE;
        int slotZ = lotIndex / MesaPlan.SIZE;
        int ring = slotZ == 0 ? slotX
                : slotZ == MesaPlan.SIZE - 1 ? MesaPlan.SIZE + 2 * (MesaPlan.SIZE - 2) + slotX
                : MesaPlan.SIZE + 2 * (slotZ - 1) + (slotX == 0 ? 0 : 1);
        long mesa = ScatterRandom.mix64(((long) ((centerX >> 4) - slotX) << 32) ^ (((centerZ >> 4) - slotZ) & 0xffffffffL));
        return ring + (int) (mesa & 0xffff);
    }
}
