package com.trapicheocity.gametest;

import com.trapicheocity.worldgen.city.building.BuildingVillagers;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Convivencia con los mods opcionales {@code trapicheo} (Proveedores y tendero de armas) y {@code strikearsenal} (las
 * armas). Se ejecutan con y sin ellos ({@code -Pdevmods=...}): sin ninguno todo tiene que salir igual de sano, con aldeanos
 * verdes y el armero normal; con ellos, el tendero vende armas por dinero de Trapicheo y hay Proveedores en los pisos.
 */
public final class CityResidentsGameTests {
    private static final boolean TRAPICHEO = FabricLoader.getInstance().isModLoaded("trapicheo");
    private static final boolean STRIKE = FabricLoader.getInstance().isModLoaded("strikearsenal");

    private static BoundingBox box(GameTestHelper helper) {
        BlockPos origin = helper.absolutePos(new BlockPos(2, 1, 2));
        return new BoundingBox(origin.getX() - 4, origin.getY() - 4, origin.getZ() - 4, origin.getX() + 40,
                origin.getY() + 40, origin.getZ() + 40);
    }

    /** Pone los aldeanos de una plantilla (como al generar) y devuelve los que han aparecido. */
    private static List<Villager> spawn(GameTestHelper helper, String template, long seed) {
        return spawn(helper, template, seed, 0);
    }

    private static List<Villager> spawn(GameTestHelper helper, String template, long seed, int turn) {
        BlockPos origin = helper.absolutePos(new BlockPos(2, 1, 2));
        BoundingBox all = box(helper);
        BuildingVillagers.spawn(helper.getLevel(), Identifier.fromNamespaceAndPath("trapicheocity", template),
                new StructurePlaceSettings(), origin, all, seed, turn);
        return helper.getLevel().getEntities(EntityTypes.VILLAGER, AABB.of(all), v -> true);
    }

    private static String profession(Villager villager) {
        return villager.getVillagerData().profession().getRegisteredName();
    }

    /** El armero de la armería es el tendero de Trapicheo si está el mod (con todo su catálogo de pago en dinero), si no el normal. */
    @GameTest(maxTicks = 40)
    public void armeryKeeperSellsForTrapicheoMoney(GameTestHelper helper) {
        Villager keeper = null;
        for (long seed = 0; seed < 64 && keeper == null; seed++) {
            for (Villager v : spawn(helper, "city/pisos/gris_bajo_middle_armeria", seed)) {
                if (!profession(v).equals("minecraft:nitwit")) keeper = v;
            }
            if (keeper == null) helper.getLevel().getEntities(EntityTypes.VILLAGER, AABB.of(box(helper)), v -> true).forEach(Villager::discard);
        }
        helper.assertTrue(keeper != null, "no salio el armero de la armeria");
        helper.assertTrue(keeper.entityTags().contains(BuildingVillagers.RESIDENT_TAG), "sin etiqueta de vecino");
        if (!TRAPICHEO) {
            helper.assertValueEqual("minecraft:weaponsmith", profession(keeper), "armero sin Trapicheo");
            helper.succeed();
            return;
        }
        helper.assertValueEqual("trapicheo:gunsmith", profession(keeper), "tendero con Trapicheo");
        List<String> results = new ArrayList<>();
        long max = 0;
        for (MerchantOffer offer : keeper.getOffers()) {
            results.add(BuiltInRegistries.ITEM.getKey(offer.getResult().getItem()).toString());
            long price = 0;
            for (ItemStack cost : new ItemStack[]{offer.getCostA(), offer.getCostB()}) {
                if (cost.isEmpty()) continue;
                String id = BuiltInRegistries.ITEM.getKey(cost.getItem()).toString();
                helper.assertTrue(id.startsWith("trapicheo:bill_"), "pide " + id + " en vez de dinero de Trapicheo");
                price += (long) cost.getCount() * Integer.parseInt(id.substring("trapicheo:bill_".length()));
            }
            max = Math.max(max, price);
        }
        helper.assertTrue(results.size() >= 2, "el tendero casi no vende nada: " + results);
        helper.assertTrue(results.contains("trapicheo:baseball_bat") && results.contains("trapicheo:knife"), "faltan bate o navaja: " + results);
        helper.assertTrue(!results.contains("trapicheo:baton"), "la porra solo la venden los policias: " + results);
        if (STRIKE) {
            helper.assertTrue(results.contains("strikearsenal:ak47") && results.contains("strikearsenal:awp"),
                    "faltan armas de Strike Arsenal: " + results);
            helper.assertTrue(max >= 10000, "el arma mas cara deberia costar miles: " + max);
        } else {
            helper.assertTrue(results.stream().noneMatch(r -> r.startsWith("strikearsenal:")), "vende armas que no existen");
        }
        helper.succeed();
    }

    /** Las tiendas de ultramarinos traen tenderos de Trapicheo con ingredientes al azar (sin armas); sin el mod, aldeanos verdes. */
    @GameTest(maxTicks = 40)
    public void groceryShopsGetShopkeepers(GameTestHelper helper) {
        Set<Set<String>> stocks = new HashSet<>();
        int keepers = 0;
        for (String template : new String[]{"city/pisos/gris_bajo_middle_tienda_colmado", "city/pisos/ladrillo_bajo_middle_tienda_curiosidades"}) {
            for (long seed = 0; seed < 6; seed++) {
                List<Villager> found = spawn(helper, template, seed);
                for (Villager v : found) {
                    if (v.getVillagerData().profession().is(net.minecraft.world.entity.npc.villager.VillagerProfession.NITWIT)) continue;
                    if (!TRAPICHEO) continue;
                    if (profession(v).equals("trapicheo:shopkeeper")) {
                        keepers++;
                        Set<String> items = new TreeSet<>();
                        for (MerchantOffer offer : v.getOffers()) {
                            String id = BuiltInRegistries.ITEM.getKey(offer.getResult().getItem()).toString();
                            helper.assertTrue(!id.equals("minecraft:air") && !id.startsWith("strikearsenal:") && !id.equals("trapicheo:baton")
                                    && !id.equals("trapicheo:flavoring"), "el tendero vende algo raro: " + id);
                            items.add(id);
                        }
                        helper.assertTrue(items.size() >= 4, "genero escaso: " + items);
                        stocks.add(items);
                    }
                }
                helper.getLevel().getEntities(EntityTypes.VILLAGER, AABB.of(box(helper)), v -> true).forEach(Villager::discard);
            }
        }
        if (TRAPICHEO) {
            helper.assertTrue(keepers >= 12, "tenderos de ultramarinos: " + keepers);
            helper.assertTrue(stocks.size() >= 6, "los tenderos tienen casi el mismo genero: " + stocks.size());
        }
        helper.succeed();
    }

    /** Los pisos reciben Proveedores de Trapicheo que no pierden la profesion; sin el mod, solo aldeanos verdes. */
    @GameTest(maxTicks = 80)
    public void flatsGetSuppliersOnlyWithTrapicheo(GameTestHelper helper) {
        Set<String> seen = new TreeSet<>();
        List<Villager> suppliers = new ArrayList<>();
        for (String template : BuildingVillagers.templates()) {
            for (long seed = 0; seed < 6; seed++) { // seis turnos: la rueda entera
                for (Villager v : spawn(helper, template, seed, (int) seed)) {
                    seen.add(profession(v));
                    if (profession(v).startsWith("trapicheo:supplier")) suppliers.add(v);
                }
                helper.getLevel().getEntities(EntityTypes.VILLAGER, AABB.of(box(helper)), v -> true).stream()
                        .filter(v -> !suppliers.contains(v)).forEach(Villager::discard);
            }
        }
        if (!TRAPICHEO) {
            helper.assertTrue(seen.stream().allMatch(p -> p.equals("minecraft:nitwit") || p.equals("minecraft:weaponsmith")),
                    "profesiones sin Trapicheo: " + seen);
            helper.succeed();
            return;
        }
        helper.assertTrue(!suppliers.isEmpty(), "ningun Proveedor en los pisos: " + seen);
        for (String type : List.of("supplier", "supplier_mushroom", "supplier_nebula", "supplier_prisma", "supplier_tech", "supplier_flavor")) {
            helper.assertTrue(seen.contains("trapicheo:" + type), "falta " + type + " en los pisos: " + seen);
        }
        helper.assertTrue(seen.contains("minecraft:nitwit"), "ya no hay aldeanos verdes: " + seen);
        // Un Proveedor sin hogar lo vuelve aldeano normal Trapicheo al cargar: tienen que seguir siendolo pasado un rato.
        helper.runAfterDelay(40, () -> {
            for (Villager v : suppliers) {
                helper.assertTrue(profession(v).startsWith("trapicheo:supplier"), "perdio la profesion: " + profession(v));
                helper.assertTrue(v.getOffers().size() > 0, "Proveedor sin tratos: " + profession(v));
            }
            suppliers.forEach(Villager::discard);
            helper.succeed();
        });
    }

    /** Un id que no existe en el juego cae al siguiente de la lista y, al final, al aldeano verde. */
    @GameTest(maxTicks = 5)
    public void unknownProfessionsFallBack(GameTestHelper helper) {
        helper.assertValueEqual("minecraft:nitwit",
                BuildingVillagers.resolveProfession("nomod:nada|minecraft:nitwit").identifier().toString(), "cae al verde");
        helper.assertValueEqual("minecraft:weaponsmith",
                BuildingVillagers.resolveProfession("nomod:nada|minecraft:weaponsmith|minecraft:nitwit").identifier().toString(), "segundo");
        helper.assertValueEqual("minecraft:nitwit", BuildingVillagers.resolveProfession("nomod:a|nomod:b").identifier().toString(), "ninguno");
        helper.succeed();
    }
}
