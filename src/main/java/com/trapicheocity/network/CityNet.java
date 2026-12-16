package com.trapicheocity.network;

import com.trapicheocity.TrapicheoCity;
import net.minecraft.resources.Identifier;

public final class CityNet {
    public static final Identifier OPEN_EDITOR = TrapicheoCity.id("open_editor");
    public static final Identifier SYNC_CONFIG = TrapicheoCity.id("sync_config");
    public static final Identifier SAVE_RULE = TrapicheoCity.id("save_rule");
    public static final Identifier DELETE_RULE = TrapicheoCity.id("delete_rule");

    private CityNet() {}
}
