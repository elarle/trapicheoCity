package com.trapicheocity.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record OpenMesaBuilderPayload(int mesaStartChunkX, int mesaStartChunkZ, int clickedChunkX, int clickedChunkZ,
                                     long worldSeed, String configJson) implements CustomPacketPayload {
    public static final Type<OpenMesaBuilderPayload> TYPE = new Type<>(CityNet.OPEN_MESA_BUILDER);
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenMesaBuilderPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, OpenMesaBuilderPayload::mesaStartChunkX,
            ByteBufCodecs.VAR_INT, OpenMesaBuilderPayload::mesaStartChunkZ,
            ByteBufCodecs.VAR_INT, OpenMesaBuilderPayload::clickedChunkX,
            ByteBufCodecs.VAR_INT, OpenMesaBuilderPayload::clickedChunkZ,
            ByteBufCodecs.VAR_LONG, OpenMesaBuilderPayload::worldSeed,
            ByteBufCodecs.STRING_UTF8, OpenMesaBuilderPayload::configJson,
            OpenMesaBuilderPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
