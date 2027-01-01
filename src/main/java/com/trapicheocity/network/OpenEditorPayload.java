package com.trapicheocity.network;

import com.trapicheocity.worldgen.city.config.ChunkTypeId;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record OpenEditorPayload(int chunkX, int chunkZ, int localX, int localZ, int y, long worldSeed, String chunkType, String configJson) implements CustomPacketPayload {
    public static final Type<OpenEditorPayload> TYPE = new Type<>(CityNet.OPEN_EDITOR);
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenEditorPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, OpenEditorPayload::chunkX,
            ByteBufCodecs.VAR_INT, OpenEditorPayload::chunkZ,
            ByteBufCodecs.VAR_INT, OpenEditorPayload::localX,
            ByteBufCodecs.VAR_INT, OpenEditorPayload::localZ,
            ByteBufCodecs.VAR_INT, OpenEditorPayload::y,
            ByteBufCodecs.VAR_LONG, OpenEditorPayload::worldSeed,
            ByteBufCodecs.STRING_UTF8, OpenEditorPayload::chunkType,
            ByteBufCodecs.STRING_UTF8, OpenEditorPayload::configJson,
            OpenEditorPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public ChunkTypeId chunkTypeId() { return ChunkTypeId.valueOf(chunkType.toUpperCase()); }
}
