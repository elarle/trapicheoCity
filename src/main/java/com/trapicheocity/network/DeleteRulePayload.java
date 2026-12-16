package com.trapicheocity.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record DeleteRulePayload(String ruleId) implements CustomPacketPayload {
    public static final Type<DeleteRulePayload> TYPE = new Type<>(CityNet.DELETE_RULE);
    public static final StreamCodec<RegistryFriendlyByteBuf, DeleteRulePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, DeleteRulePayload::ruleId,
            DeleteRulePayload::new
    );
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
