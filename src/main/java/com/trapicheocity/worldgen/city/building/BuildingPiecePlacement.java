package com.trapicheocity.worldgen.city.building;

import com.trapicheocity.worldgen.city.config.PieceRole;
import net.minecraft.resources.Identifier;

public record BuildingPiecePlacement(
        Identifier templateId,
        PieceRole role,
        String variantName,
        int yOffset
) {}
