package com.trapicheocity.worldgen.city.config;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

public final class CityServerEvents {
    private static boolean registered;

    private CityServerEvents() {}

    public static void register() {
        if (registered) return;
        registered = true;
        com.trapicheocity.worldgen.city.CityGolemGuard.register();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            CityConfigManager.get(server); // load saved config into snapshot
        });
    }
}
