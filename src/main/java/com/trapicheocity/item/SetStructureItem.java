package com.trapicheocity.item;

import com.trapicheocity.network.CityPayloads;
import com.trapicheocity.worldgen.city.CityConfig;
import com.trapicheocity.worldgen.city.CityLayout;
import com.trapicheocity.worldgen.city.config.ChunkTypeId;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public class SetStructureItem extends Item {
    public SetStructureItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.PASS;
        }
        if (!player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) {
            player.sendSystemMessage(Component.literal("Set Structure requires operator permission."));
            return InteractionResult.FAIL;
        }
        BlockPos pos = context.getClickedPos();
        int chunkX = pos.getX() >> 4;
        int chunkZ = pos.getZ() >> 4;
        int localX = pos.getX() & 15;
        int localZ = pos.getZ() & 15;
        CityLayout layout = new CityLayout(CityConfig.defaults());
        ChunkTypeId type = layout.chunkEsInterseccion(chunkX, chunkZ) ? ChunkTypeId.INTERSECTION
                : layout.chunkEsCalleX(chunkX, chunkZ) || layout.chunkEsCalleZ(chunkX, chunkZ) ? ChunkTypeId.STREET
                : ChunkTypeId.MESA;
        CityPayloads.openEditor(player, chunkX, chunkZ, localX, localZ, pos.getY(), type.name().toLowerCase());
        player.sendSystemMessage(Component.literal("City editor: " + type.name().toLowerCase() + " chunk [" + chunkX + "," + chunkZ + "] local " + localX + "," + localZ));
        return InteractionResult.SUCCESS;
    }
}
