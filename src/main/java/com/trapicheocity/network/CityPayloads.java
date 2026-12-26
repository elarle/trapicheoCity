package com.trapicheocity.network;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.trapicheocity.worldgen.city.config.CityConfigManager;
import com.trapicheocity.worldgen.city.config.CityEditorConfig;
import com.trapicheocity.worldgen.city.config.MesaPlan;
import com.trapicheocity.worldgen.city.config.PlacementRule;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

public final class CityPayloads {
    private static final Gson GSON = new Gson();
    private static boolean commonRegistered;
    private static boolean serverRegistered;

    private CityPayloads() {}

    public static synchronized void registerCommon() {
        if (commonRegistered) return;
        PayloadTypeRegistry<RegistryFriendlyByteBuf> s2c = PayloadTypeRegistry.clientboundPlay();
        PayloadTypeRegistry<RegistryFriendlyByteBuf> c2s = PayloadTypeRegistry.serverboundPlay();
        s2c.register(OpenEditorPayload.TYPE, OpenEditorPayload.CODEC);
        s2c.register(OpenMesaBuilderPayload.TYPE, OpenMesaBuilderPayload.CODEC);
        s2c.register(SyncConfigPayload.TYPE, SyncConfigPayload.CODEC);
        c2s.register(SaveRulePayload.TYPE, SaveRulePayload.CODEC);
        c2s.register(DeleteRulePayload.TYPE, DeleteRulePayload.CODEC);
        c2s.register(SaveMesaPlanPayload.TYPE, SaveMesaPlanPayload.CODEC);
        commonRegistered = true;
    }

    public static synchronized void registerServerReceivers() {
        if (serverRegistered) return;
        ServerPlayNetworking.registerGlobalReceiver(SaveRulePayload.TYPE, (payload, context) -> {
            context.server().execute(() -> {
                ServerPlayer player = context.player();
                if (!player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) return;
                PlacementRule rule = PlacementRule.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(payload.ruleJson())).result().orElse(null);
                if (rule == null) return;
                CityEditorConfig next = CityConfigManager.update(player.level(), cfg -> cfg.withRule(rule));
                syncTo(player, next);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(DeleteRulePayload.TYPE, (payload, context) -> {
            context.server().execute(() -> {
                ServerPlayer player = context.player();
                if (!player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) return;
                CityEditorConfig next = CityConfigManager.update(player.level(), cfg -> cfg.withoutRule(payload.ruleId()));
                syncTo(player, next);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(SaveMesaPlanPayload.TYPE, (payload, context) -> {
            context.server().execute(() -> {
                ServerPlayer player = context.player();
                if (!player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) return;
                MesaPlan plan = MesaPlan.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(payload.mesaPlanJson()))
                        .result().orElse(null);
                if (plan == null) return;
                CityEditorConfig next = CityConfigManager.update(player.level(), cfg -> cfg.withMesaPlan(plan));
                syncTo(player, next);
            });
        });
        serverRegistered = true;
    }

    public static void openEditor(ServerPlayer player, int chunkX, int chunkZ, int localX, int localZ, int y, String chunkType) {
        CityEditorConfig config = CityConfigManager.get(player.level());
        ServerPlayNetworking.send(player, new OpenEditorPayload(chunkX, chunkZ, localX, localZ, y, player.level().getSeed(), chunkType, toJson(config)));
    }

    public static void openMesaBuilder(ServerPlayer player, int mesaStartChunkX, int mesaStartChunkZ, int clickedChunkX, int clickedChunkZ) {
        CityEditorConfig config = CityConfigManager.get(player.level());
        ServerPlayNetworking.send(player, new OpenMesaBuilderPayload(mesaStartChunkX, mesaStartChunkZ, clickedChunkX, clickedChunkZ,
                player.level().getSeed(), toJson(config)));
    }

    public static void syncTo(ServerPlayer player, CityEditorConfig config) {
        ServerPlayNetworking.send(player, new SyncConfigPayload(toJson(config)));
    }

    public static String toJson(CityEditorConfig config) {
        return GSON.toJson(CityEditorConfig.CODEC.encodeStart(JsonOps.INSTANCE, config).result().orElseThrow());
    }

    public static CityEditorConfig fromJson(String json) {
        return CityEditorConfig.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).result().orElse(CityEditorConfig.defaults());
    }

    public static String ruleToJson(PlacementRule rule) {
        return GSON.toJson(PlacementRule.CODEC.encodeStart(JsonOps.INSTANCE, rule).result().orElseThrow());
    }

    public static String mesaPlanToJson(MesaPlan plan) {
        return GSON.toJson(MesaPlan.CODEC.encodeStart(JsonOps.INSTANCE, plan).result().orElseThrow());
    }
}
