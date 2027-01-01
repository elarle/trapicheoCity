package com.trapicheocity.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

public class TrapicheoCityClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// Solo desarrollo (-Dtrapicheo.tour=true): el servidor del recorrido teletransporta al jugador a puntos fijos
		// cada 160 ticks; aquí se sacan capturas (carpeta run-city/screenshots) sin menús ni interfaz de por medio.
		// Los de las tiendas (-Dtour=armeria, -Dtour=tiendas, -Dtour=camello) no pasan por aquí: enseñan menús y piden ellos las capturas (CityTestClient).
		String tour = System.getProperty("trapicheo.tour", "false");
		if (!java.util.Set.of("false", "armeria", "tiendas", "camello").contains(tour)) {
			int[] ticks = {0};
			ClientTickEvents.END_CLIENT_TICK.register(mc -> {
				if (mc.level == null || mc.player == null) {
					return;
				}
				ticks[0]++;
				mc.options.pauseOnLostFocus = false;
				if (mc.gui.screen() != null) {
					mc.gui.setScreen(null);
				}
				if (ticks[0] % 160 == 120) {
					Screenshot.grab(mc.gameDirectory, mc.gameRenderer.mainRenderTarget(), message -> { });
				}
			});
		}
	}
}
