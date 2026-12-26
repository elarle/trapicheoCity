package com.trapicheocity.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record SaveMesaPlanPayload(String mesaPlanJson) implements CustomPacketPayload {
    public static final Type<SaveMesaPlanPayload> TYPE = new Type<>(CityNet.SAVE_MESA_PLAN);
    public static final StreamCodec<RegistryFriendlyByteBuf, SaveMesaPlanPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, SaveMesaPlanPayload::mesaPlanJson,
            SaveMesaPlanPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
