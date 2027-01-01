package com.trapicheocity.worldgen.city;

import com.trapicheocity.worldgen.ModBiomes;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.golem.IronGolem;

/**
 * Los aldeanos de los edificios duermen y trabajan juntos y eso hace aparecer golems de hierro por toda la ciudad.
 * Aquí no pintan nada: se descartan los golems de aldea (no construidos por un jugador) que aparecen en el bioma ciudad.
 */
public final class CityGolemGuard {
    private static boolean registered;

    private CityGolemGuard() {}

    public static void register() {
        if (registered) return;
        registered = true;
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof IronGolem golem && !golem.isPlayerCreated() && level instanceof ServerLevel server
                    && server.getBiome(golem.blockPosition()).is(ModBiomes.CITY)) {
                server.getServer().execute(golem::discard);
            }
        });
    }
}
