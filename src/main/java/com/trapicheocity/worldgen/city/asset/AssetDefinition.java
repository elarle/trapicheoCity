package com.trapicheocity.worldgen.city.asset;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;

public record AssetDefinition(
        Identifier templateId,
        BlockPos templateAnchor,
        Direction authoredFacing
) {
    public AssetDefinition {
        if (templateAnchor == null) templateAnchor = BlockPos.ZERO;
        if (authoredFacing == null) authoredFacing = Direction.NORTH;
    }

    public static AssetDefinition of(String namespace, String path) {
        return new AssetDefinition(Identifier.fromNamespaceAndPath(namespace, path), BlockPos.ZERO, Direction.NORTH);
    }
}
