package com.trapicheocity.item;

import com.trapicheocity.TrapicheoCity;
// item group registration omitted in this environment; item is available via /trapicheocity give
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;

import java.util.function.Function;

public final class ModItems {
    public static final Item SET_STRUCTURE = register("set_structure", SetStructureItem::new, new Item.Properties().stacksTo(1));
    public static final Item MESA_BUILDER = register("mesa_builder", MesaBuilderItem::new, new Item.Properties().stacksTo(1));

    private ModItems() {}

    public static void register() {
        // no-op: use /trapicheocity give set_structure
    }

    private static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, TrapicheoCity.id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
    }
}
