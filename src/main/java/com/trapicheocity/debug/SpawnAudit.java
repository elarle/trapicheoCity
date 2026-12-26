package com.trapicheocity.debug;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.List;

/**
 * Solo desarrollo: busca celdas donde el juego dejaría aparecer un monstruo, con las mismas comprobaciones que
 * {@code NaturalSpawner} (suelo válido, hueco libre para su caja) y la luz de bloque real del motor.
 */
public final class SpawnAudit {
    /** Alto y bajo: la araña cabe donde el zombi no. */
    private static final List<EntityType<?>> MONSTERS = List.of(EntityTypes.ZOMBIE, EntityTypes.SPIDER);

    /** Resultado: celdas válidas para un monstruo si hubiese oscuridad, y las que de verdad están a oscuras. */
    public record Result(int candidates, List<BlockPos> dark) {}

    private SpawnAudit() {}

    /** Un monstruo podría aparecer en la celda si la luz lo permitiese. */
    public static boolean fits(ServerLevel level, BlockPos pos) {
        for (EntityType<?> type : MONSTERS) {
            if (SpawnPlacements.isSpawnPositionOk(type, level, pos)
                    && level.noCollision(type.getSpawnAABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5))) {
                return true;
            }
        }
        return false;
    }

    /** Recorre la caja; {@code dark} son las celdas con luz de bloque dentro del límite de aparición de la dimensión. */
    public static Result scan(ServerLevel level, BoundingBox box) {
        int limit = level.dimensionType().monsterSpawnBlockLightLimit();
        int candidates = 0;
        List<BlockPos> dark = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (!fits(level, pos)) continue;
            candidates++;
            if (level.getBrightness(LightLayer.BLOCK, pos) <= limit) dark.add(pos.immutable());
        }
        return new Result(candidates, dark);
    }
}
