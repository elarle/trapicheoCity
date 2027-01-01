package com.trapicheocity.worldgen.city.mesa;

import java.util.Map;
import java.util.function.Supplier;

/** Registro de estilos de meseta por id. Para añadir uno: una clase nueva y una línea aquí. */
public final class MesaDistrictStyles {
    public static final String TAIGA_VILLAGE = "taiga_village";
    public static final String CITY_BLOCKS = "city_blocks";
    /** Sin decorador de meseta: edificios por chunk con kits bajo/medio/azotea (BuildingResolver y editor en el juego). */
    public static final String KITS = "kits";

    private static final Map<String, Supplier<MesaDistrictStyle>> STYLES = Map.of(
            TAIGA_VILLAGE, TaigaVillageStyle::new,
            CITY_BLOCKS, CityBlocksStyle::new
    );

    private MesaDistrictStyles() {}

    public static MesaDistrictStyle byId(String id) {
        Supplier<MesaDistrictStyle> supplier = STYLES.get(id);
        if (supplier == null) {
            throw new IllegalArgumentException("Unknown mesa style '" + id + "', available: " + STYLES.keySet());
        }
        return supplier.get();
    }
}
