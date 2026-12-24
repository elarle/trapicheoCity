package com.trapicheocity.client;

import com.trapicheocity.client.editor.CityEditorScreen;
import com.trapicheocity.client.editor.CityEditorState;
import com.trapicheocity.client.editor.CityPreviewRenderer;
import com.trapicheocity.network.CityPayloads;
import com.trapicheocity.network.OpenEditorPayload;
import com.trapicheocity.network.SyncConfigPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

public class TrapicheoCityClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		CityPreviewRenderer.register();
		ClientPlayNetworking.registerGlobalReceiver(OpenEditorPayload.TYPE, (payload, context) -> {
			context.client().execute(() -> {
				CityEditorState.config = CityPayloads.fromJson(payload.configJson());
				CityEditorState.contextChunkX = payload.chunkX();
				CityEditorState.contextChunkZ = payload.chunkZ();
				CityEditorState.contextLocalX = payload.localX();
				CityEditorState.contextLocalZ = payload.localZ();
				CityEditorState.contextY = payload.y();
				CityEditorState.previewChunkType = payload.chunkTypeId();
				CityEditorScreen editor = new CityEditorScreen(
						payload.chunkX(), payload.chunkZ(), payload.localX(), payload.localZ(), payload.y(),
						payload.chunkTypeId(), CityEditorState.config);
				CityEditorState.screen = editor;
				Minecraft.getInstance().setScreenAndShow(editor);
			});
		});
		ClientPlayNetworking.registerGlobalReceiver(SyncConfigPayload.TYPE, (payload, context) -> {
			context.client().execute(() -> {
				CityEditorState.config = CityPayloads.fromJson(payload.configJson());
				if (CityEditorState.screen != null) {
					CityEditorState.screen.applyConfig(CityEditorState.config);
				}
			});
		});
	}
}
