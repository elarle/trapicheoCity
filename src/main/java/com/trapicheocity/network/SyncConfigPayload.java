package com.trapicheocity.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record SyncConfigPayload(String configJson) implements CustomPacketPayload {
    public static final Type<SyncConfigPayload> TYPE = new Type<>(CityNet.SYNC_CONFIG);
    public static final StreamCodec<RegistryFriendlyByteBuf, SyncConfigPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, SyncConfigPayload::configJson,
            SyncConfigPayload::new
    );
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
