package com.trapicheocity.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record SaveRulePayload(String ruleJson) implements CustomPacketPayload {
    public static final Type<SaveRulePayload> TYPE = new Type<>(CityNet.SAVE_RULE);
    public static final StreamCodec<RegistryFriendlyByteBuf, SaveRulePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, SaveRulePayload::ruleJson,
            SaveRulePayload::new
    );
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
