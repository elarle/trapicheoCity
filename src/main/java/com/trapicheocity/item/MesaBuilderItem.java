package com.trapicheocity.item;

import com.trapicheocity.network.CityPayloads;
import com.trapicheocity.worldgen.city.CityConfig;
import com.trapicheocity.worldgen.city.CityLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public class MesaBuilderItem extends Item {
    public MesaBuilderItem(Properties properties) {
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
            player.sendSystemMessage(Component.literal("Mesa Builder requiere permiso de operador."));
            return InteractionResult.FAIL;
        }
        BlockPos pos = context.getClickedPos();
        int chunkX = pos.getX() >> 4;
        int chunkZ = pos.getZ() >> 4;
        CityConfig config = CityConfig.defaults();
        CityLayout layout = new CityLayout(config);
        if (layout.esCarreteraChunk(chunkX, chunkZ)) {
            player.sendSystemMessage(Component.literal("Usa el Mesa Builder sobre un chunk de mesa (no calle)."));
            return InteractionResult.FAIL;
        }
        int range = config.mesaRange();
        int mesaStartX = Math.floorDiv(chunkX, range) * range + 1;
        int mesaStartZ = Math.floorDiv(chunkZ, range) * range + 1;
        CityPayloads.openMesaBuilder(player, mesaStartX, mesaStartZ, chunkX, chunkZ);
        player.sendSystemMessage(Component.literal("Mesa Builder: mesa [" + mesaStartX + "," + mesaStartZ + "]"));
        return InteractionResult.SUCCESS;
    }
}
