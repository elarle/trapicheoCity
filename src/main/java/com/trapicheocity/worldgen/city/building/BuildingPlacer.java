package com.trapicheocity.worldgen.city.building;

import com.trapicheocity.worldgen.city.DecorationContext;
import com.trapicheocity.worldgen.city.asset.ScatterRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** Places building pieces clipped to the current chunk so multi-chunk buildings are safe during decoration. */
public final class BuildingPlacer {
    private BuildingPlacer() {}

    public static void placeClipped(DecorationContext ctx, BuildingPlacement building, String scatterId) {
        var level = ctx.level();
        var serverLevel = level.getLevel();
        if (!(serverLevel instanceof ServerLevel server)) return;

        int chunkX = ctx.scatterContext().chunkX();
        int chunkZ = ctx.scatterContext().chunkZ();
        int minX = chunkX << 4;
        int minZ = chunkZ << 4;
        BoundingBox chunkBounds = new BoundingBox(
                minX, ctx.chunk().getMinY(), minZ,
                minX + 15, ctx.chunk().getMinY() + ctx.chunk().getHeight() - 1, minZ + 15);

        long worldSeed = ctx.scatterContext().worldSeed();
        // De arriba abajo: los faroles colgados del último piso de cada pieza cuelgan de la losa de la pieza de encima, que
        // debe existir ya al colocarlos (si no, el bloque no sobrevive y el piso queda a oscuras).
        for (BuildingPiecePlacement piece : building.pieces().reversed()) {
            var optional = server.getStructureTemplateManager().get(piece.templateId());
            if (optional.isEmpty()) continue;
            StructureTemplate template = optional.get();
            var size = template.getSize();
            if (size.getX() <= 0 || size.getY() <= 0 || size.getZ() <= 0) continue;
            BlockPos pivot = new BlockPos(size.getX() / 2, 0, size.getZ() / 2);
            BlockPos origin = new BlockPos(
                    building.centerX() - pivot.getX(),
                    building.baseY() + piece.yOffset(),
                    building.centerZ() - pivot.getZ());
            Rotation rotation = rotationFromTo(Direction.NORTH, building.facing());

            StructurePlaceSettings probe = new StructurePlaceSettings()
                    .setRotation(rotation)
                    .setRotationPivot(pivot)
                    .setIgnoreEntities(true);
            BoundingBox bounds = template.getBoundingBox(probe, origin);
            // Con tamaño par, girar 90 grados alrededor de un pivote entero desplaza la caja un bloque: se recoloca para que
            // la pieza ocupe exactamente su chunk (centro del lote +-tamaño/2), gire como gire.
            int wantMinX = building.centerX() - bounds.getXSpan() / 2;
            int wantMinZ = building.centerZ() - bounds.getZSpan() / 2;
            origin = origin.offset(wantMinX - bounds.minX(), 0, wantMinZ - bounds.minZ());
            bounds = template.getBoundingBox(probe, origin);
            if (!allColumnsCity(ctx, bounds)) continue;

            StructurePlaceSettings settings = probe.copy().setBoundingBox(chunkBounds);
            long seed = ScatterRandom.placementSeed(worldSeed, scatterId, piece.templateId().toString(),
                    building.centerX(), building.baseY() + piece.yOffset(), building.centerZ());
            template.placeInWorld(level, origin, origin, settings,
                    RandomSource.create(seed), Block.UPDATE_CLIENTS);
            // cada chunk recorre todos los edificios de la meseta: los voladizos, solo con el chunk propio de la pieza
            if (chunkBounds.isInside(new BlockPos(bounds.minX(), bounds.minY(), bounds.minZ()))) {
                BuildingOverhangs.place(ctx, piece.templateId(), settings, origin);
            }
            BuildingVillagers.spawn(level, piece.templateId(), settings, origin, chunkBounds, seed, building.turn());
            BuildingCushions.spawn(level, piece.templateId(), settings, origin, chunkBounds);
        }
    }

    private static boolean allColumnsCity(DecorationContext ctx, BoundingBox bounds) {
        for (int x = bounds.minX(); x <= bounds.maxX(); x++) {
            for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
                if (!ctx.biomeMask().isCity(ctx.chunk(), x, z)) return false;
            }
        }
        return true;
    }

    private static Rotation rotationFromTo(Direction authored, Direction target) {
        if (authored == target) return Rotation.NONE;
        if (target == authored.getClockWise()) return Rotation.CLOCKWISE_90;
        if (target == authored.getOpposite()) return Rotation.CLOCKWISE_180;
        if (target == authored.getCounterClockWise()) return Rotation.COUNTERCLOCKWISE_90;
        return Rotation.NONE;
    }
}
