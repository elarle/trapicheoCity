package com.trapicheocity.debug;

import com.trapicheocity.TrapicheoCity;
import com.trapicheocity.worldgen.city.building.BuildingVillagers;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Solo desarrollo ({@code -Dtour=armeria}, con {@code -Pdevmods=trapicheo.jar,strikearsenal.jar}): censo de vecinos, visita a la
 * armería, compra de un arma, primer plano de los rasgos de Dealer, un día entero de juego y descarga del chunk para comprobar que
 * nadie pierde el oficio. Las capturas las hace el cliente ({@code CityTestClient}), que lee {@link #CLIENT}.
 */
public final class ShopTour {
    /** Órdenes para el cliente: "shot nombre", "scroll n", "slot n", "close", "log", "sneak on|off", "fire on|off". */
    public static final Queue<String> CLIENT = new ConcurrentLinkedQueue<>();
    private static final String[] LOOKS = {"earring", "eyebrow_slit", "neck_tattoo", "scar", "chain", "arm_tattoo"};

    private record Step(int waitAfter, Runnable action) {}

    private final Deque<Step> steps = new ArrayDeque<>();
    private final Map<UUID, String> professions = new LinkedHashMap<>();
    private final Map<UUID, Vec3> homes = new HashMap<>();
    private final ServerPlayer player;
    private final java.util.List<Villager> shopkeepers = new java.util.ArrayList<>();
    private Villager keeper;
    private Villager supplier;
    private int wait = 100;

    private ShopTour(ServerPlayer player) {
        this.player = player;
    }

    static void start(ServerPlayer player, BlockPos around) {
        start(player, around, false);
    }

    /** {@code groceries}: en vez de la armería, visita las tiendas de ultramarinos y fotografía los rasgos de Dealer de pie. */
    static void start(ServerPlayer player, BlockPos around, boolean groceries) {
        ShopTour tour = new ShopTour(player);
        for (double[] v : CityEdgeTour.views(player.level(), around)) {
            if (v[4] == 60) { // el patio de cada ciudad
                tour.step(400, () -> tour.goTo(v[0], v[1], v[2], 0, 60));
                tour.step(1, tour::census);
            }
        }
        tour.step(20, groceries ? tour::visitGroceries : tour::visit);
        ServerTickEvents.END_SERVER_TICK.register(server -> tour.tick());
    }

    private void step(int waitAfter, Runnable action) {
        steps.add(new Step(waitAfter, action));
    }

    private void tick() {
        if (--wait > 0 || steps.isEmpty()) return;
        Step step = steps.poll();
        wait = step.waitAfter();
        step.action().run();
    }

    private static void log(String text, Object... args) {
        TrapicheoCity.LOGGER.info("[armeria] " + text, args);
    }

    private void command(String command) {
        player.level().getServer().getCommands().performPrefixedCommand(player.level().getServer().createCommandSourceStack(), command);
    }

    private void goTo(double x, double y, double z, float yaw, float pitch) {
        player.teleportTo(player.level(), x, y, z, Set.of(), yaw, pitch, true);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
    }

    private static String profession(Villager villager) {
        return villager.getVillagerData().profession().getRegisteredName();
    }

    private void census() {
        Map<String, Integer> count = new TreeMap<>();
        for (Entity entity : player.level().getAllEntities()) {
            if (!(entity instanceof Villager v) || !v.entityTags().contains(BuildingVillagers.RESIDENT_TAG)) continue;
            String job = profession(v);
            count.merge(job, 1, Integer::sum);
            TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, v.registryAccess());
            v.save(out);
            if (out.buildResult().toString().contains("trapicheo:dealer_look")) count.merge("(con rasgo de Dealer)", 1, Integer::sum);
            if (job.startsWith("trapicheo:")) {
                professions.put(v.getUUID(), job);
                homes.put(v.getUUID(), v.position());
            }
            if (job.equals("trapicheo:shopkeeper")) shopkeepers.add(v);
            if (job.equals("trapicheo:gunsmith")) keeper = v;
            if (job.startsWith("trapicheo:supplier")) supplier = v;
        }
        log("censo en {}: {}", player.blockPosition().toShortString(), count);
    }

    /** Se pone delante del aldeano, en una celda libre cercana desde la que se le ve. */
    private void face(Villager villager, double distance) {
        ServerLevel level = player.level();
        Vec3 eye = villager.getEyePosition();
        for (int i = 0; i < 16; i++) {
            double angle = Math.toRadians(villager.yBodyRot + 90 + (i % 2 == 0 ? 1 : -1) * (i + 1) / 2 * 22.5);
            Vec3 at = villager.position().add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
            if (!level.noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(at))) continue;
            if (!level.clip(new net.minecraft.world.level.ClipContext(at.add(0, 1.6, 0), eye, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, player)).getType().equals(net.minecraft.world.phys.HitResult.Type.MISS)) continue;
            Vec3 look = eye.add(0, -0.25, 0).subtract(at.add(0, player.getEyeHeight(), 0));
            goTo(at.x, at.y, at.z, (float) Math.toDegrees(Math.atan2(-look.x, look.z)),
                    (float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance())));
            return;
        }
        log("sin sitio delante de {}", villager.position());
    }

    private void visit() {
        if (keeper == null) {
            log("no hay ninguna armeria con tendero de Trapicheo");
            return;
        }
        command("gamerule minecraft:advance_time false");
        command("time set noon");
        Vec3 shop = keeper.position();
        step(60, () -> goTo(shop.x, shop.y, shop.z, 0, 0));
        step(20, () -> keeper = (Villager) player.level().getEntity(keeper.getUUID()));
        step(30, () -> face(keeper, 2.2));
        step(10, () -> CLIENT.add("shot tendero"));
        step(20, () -> keeper.mobInteract(player, InteractionHand.MAIN_HAND));
        step(5, () -> CLIENT.add("log"));
        for (int page = 0; page < 8; page++) {
            int n = page;
            step(6, () -> CLIENT.add("shot tratos_" + n));
            step(6, () -> CLIENT.add("scroll 7"));
        }
        step(10, () -> buy("strikearsenal:ak47"));
        step(10, () -> buy("strikearsenal:awp"));
        step(10, () -> buy("strikearsenal:ammo_box"));
        step(20, () -> CLIENT.add("close"));
        step(40, () -> CLIENT.add("slot " + slotOf("strikearsenal:ak47")));
        step(10, () -> CLIENT.add("shot arma"));
        step(6, () -> CLIENT.add("fire on"));
        step(3, () -> CLIENT.add("shot arma_disparo"));
        step(30, () -> CLIENT.add("fire off"));
        step(20, () -> log("arma tras disparar: {}", player.getMainHandItem().getComponentsPatch()));
        step(10, () -> CLIENT.add("slot 0"));
        step(1, () -> CLIENT.add("sneak on"));
        for (int i = 0; i < LOOKS.length; i++) {
            String look = LOOKS[i];
            BlockPos at = BlockPos.containing(shop).offset(0, 60, i * 4);
            step(5, () -> {
                command("fill %d %d %d %d %d %d minecraft:white_concrete".formatted(at.getX() - 2, at.getY() - 1, at.getZ() - 1,
                        at.getX() + 3, at.getY() - 1, at.getZ() + 1));
                command(("summon minecraft:villager %d %d %d {NoAI:1b,Rotation:[-90f,0f],Tags:[\"rasgo\"],VillagerData:{type:\"minecraft:plains\","
                        + "profession:\"minecraft:nitwit\",level:1},\"fabric:attachments\":{\"trapicheo:dealer_look\":\"%s\",\"trapicheo:dealer_asked\":0L}}")
                        .formatted(at.getX(), at.getY(), at.getZ(), look));
            });
            step(30, () -> goTo(at.getX() + 1.9, at.getY(), at.getZ() + 0.1, 90, 8));
            step(10, () -> CLIENT.add("shot rasgo_" + look));
        }
        step(5, () -> CLIENT.add("sneak off"));
        step(5, () -> command("kill @e[tag=rasgo]"));
        if (supplier != null) {
            Vec3 flat = supplier.position();
            step(100, () -> goTo(flat.x, flat.y, flat.z, 0, 0));
            step(20, () -> supplier = (Villager) player.level().getEntity(supplier.getUUID()));
            step(30, () -> face(supplier, 1.8));
            step(10, () -> CLIENT.add("shot proveedor"));
            step(20, () -> supplier.mobInteract(player, InteractionHand.MAIN_HAND));
            step(10, () -> CLIENT.add("shot proveedor_tratos"));
            step(10, () -> CLIENT.add("close"));
        }
        // Un día y pico de juego, noche incluida, con los chunks cargados, y luego descargarlos y volver.
        step(100, () -> goTo(shop.x, shop.y + 40, shop.z, 0, 90));
        step(20, () -> check("antes"));
        step(1, () -> command("gamerule minecraft:advance_time true"));
        step(12000, () -> command("tick sprint 26000"));
        step(14000, () -> check("tras 12000 ticks (medianoche)"));
        step(5, () -> check("tras 26000 ticks (otro dia)"));
        step(600, () -> goTo(shop.x + 6000, 200, shop.z, 0, 0));
        step(1, () -> log("descargado: {}", player.level().getEntity(keeper.getUUID()) == null));
        step(400, () -> goTo(shop.x, shop.y + 40, shop.z, 0, 90));
        step(20, () -> check("tras descargar y volver"));
        step(20, () -> log("fin"));
    }

    /** Tiendas de ultramarinos: cada tendero de frente (y su género), los rasgos de Dealer a la vista (de pie) y el censo de géneros. */
    private void visitGroceries() {
        command("gamerule minecraft:advance_time false");
        command("time set noon");
        log("tenderos: {}", shopkeepers.size());
        for (Villager v : shopkeepers) {
            log("tendero en {}: {}", v.blockPosition().toShortString(), v.getOffers().stream()
                    .map(o -> BuiltInRegistries.ITEM.getKey(o.getResult().getItem()).getPath()).toList());
        }
        for (int i = 0; i < Math.min(4, shopkeepers.size()); i++) {
            UUID id = shopkeepers.get(i).getUUID();
            enter(shopkeepers.get(i));
            click(id, "tienda_" + i);
        }
        // los rasgos, de pie y a distancia de charla: todos en fila
        Vec3 base = shopkeepers.isEmpty() ? player.position() : shopkeepers.get(0).position();
        BlockPos row = BlockPos.containing(base).offset(0, 60, 0);
        step(5, () -> {
            command("fill %d %d %d %d %d %d minecraft:white_concrete".formatted(row.getX() - 2, row.getY() - 1, row.getZ() - 1,
                    row.getX() + 12, row.getY() - 1, row.getZ() + 6));
            for (int i = 0; i < LOOKS.length; i++) {
                command(("summon minecraft:villager %d %d %d {NoAI:1b,Rotation:[180f,0f],Tags:[\"rasgo\"],VillagerData:{type:\"minecraft:plains\","
                        + "profession:\"minecraft:nitwit\",level:1},\"fabric:attachments\":{\"trapicheo:dealer_look\":\"%s\",\"trapicheo:dealer_asked\":0L}}")
                        .formatted(row.getX() + i * 2, row.getY(), row.getZ() + 3, LOOKS[i]));
            }
        });
        step(30, () -> goTo(row.getX() + 5, row.getY(), row.getZ() - 1, 0, 5));
        step(15, () -> CLIENT.add("shot rasgos_fila_3m"));
        for (int i = 0; i < LOOKS.length; i++) {
            int n = i;
            step(8, () -> goTo(row.getX() + n * 2 + 0.5, row.getY(), row.getZ() + 1.6, 0, 8));
            step(4, () -> CLIENT.add("shot rasgo_de_pie_" + LOOKS[n]));
        }
        step(5, () -> command("kill @e[tag=rasgo]"));
        if (!shopkeepers.isEmpty()) {
            recruit(shopkeepers.getFirst());
        }
        step(20, () -> log("fin"));
    }

    /** {@code -Dtour=camello}: menú del Dealer (panel de armas), arma a la espalda y en la mano, tiros a un monstruo y policía que acude. */
    static void startDealer(ServerPlayer player) {
        ShopTour tour = new ShopTour(player);
        tour.step(100, () -> { });
        tour.step(1, tour::visitDealer);
        ServerTickEvents.END_SERVER_TICK.register(server -> tour.tick());
    }

    private void visitDealer() {
        BlockPos o = BlockPos.containing(player.getX(), Math.min(250, player.getY() + 80), player.getZ());
        Vec3 spot = Vec3.atBottomCenterOf(o);
        command("gamerule minecraft:advance_time false");
        command("gamerule minecraft:spawn_mobs false");
        command("time set noon");
        command("fill %d %d %d %d %d %d minecraft:smooth_stone".formatted(o.getX() - 6, o.getY() - 1, o.getZ() - 8, o.getX() + 40, o.getY() - 1, o.getZ() + 8));
        UUID[] dealer = new UUID[1];
        UUID[] officer = new UUID[1];
        step(30, () -> goTo(spot.x + 2, spot.y, spot.z, 90, 0));
        step(20, () -> {
            command(("summon minecraft:villager %d %d %d {NoAI:1b,Rotation:[-90f,0f],Tags:[\"camello\"],VillagerData:{type:\"minecraft:plains\","
                    + "profession:\"minecraft:nitwit\",level:1},\"fabric:attachments\":{\"trapicheo:dealer_look\":\"chain\",\"trapicheo:dealer_asked\":0L}}")
                    .formatted(o.getX(), o.getY(), o.getZ()));
            command(("summon minecraft:villager %d %d %d {Tags:[\"poli\"],PersistenceRequired:1b,VillagerData:{type:\"minecraft:plains\","
                    + "profession:\"trapicheo:police\",level:1},Xp:1}").formatted(o.getX() + 36, o.getY(), o.getZ()));
            command("item replace entity @a hotbar.0 with trapicheo:dealer_contract[trapicheo:dealer_cut=60]");
            CLIENT.add("slot 0");
        });
        step(5, () -> {
            dealer[0] = tagged("camello");
            officer[0] = tagged("poli");
            log("camello {} policia {}", dealer[0], officer[0]);
        });
        step(1, () -> clickDealer(dealer, "camello_contrato", () -> { }));
        // Los clics se encolan delante de lo que queda por hacer: cada uno añade sus pasos al vuelo.
        step(80, () -> command("clear @a"));
        step(1, () -> clickDealer(dealer, "camello_menu", () -> { }));
        step(80, () -> command("item replace entity @a hotbar.1 with trapicheo:knife"));
        step(1, () -> clickDealer(dealer, "camello_navaja", () -> shift("trapicheo:knife")));
        step(100, () -> CLIENT.add("slot 5"));
        step(1, () -> behind(dealer, "camello_espalda_navaja"));
        step(40, () -> command("item replace entity @a hotbar.1 with strikearsenal:ak47"));
        step(1, () -> clickDealer(dealer, "camello_ak", () -> {
            player.containerMenu.quickMoveStack(player, es());
            shift("strikearsenal:ak47");
        }));
        step(100, () -> log("inventario: {}", items()));
        step(1, () -> behind(dealer, "camello_espalda_ak"));
        step(40, () -> command("clear @a"));
        step(5, () -> goTo(spot.x + 1.5, spot.y, spot.z - 2.8, 20, 5));
        step(5, () -> command("data merge entity @e[tag=camello,limit=1] {NoAI:0b}"));
        step(5, () -> command("summon minecraft:husk %d %d %d {Tags:[\"monstruo\"],PersistenceRequired:1b,attributes:[{id:\"minecraft:max_health\",base:120.0}],Health:120f}"
                .formatted(o.getX() + 12, o.getY(), o.getZ())));
        for (int i = 0; i < 12; i++) {
            int n = i;
            step(n < 6 ? 4 : 20, () -> {
                if (n % 2 == 0) CLIENT.add("shot camello_dispara_" + n);
                report(n, dealer, officer);
            });
        }
        step(5, () -> CLIENT.add("shot camello_policia"));
        // El jugador dispara: la policía, devuelta lejos, vuelve a acudir.
        step(5, () -> command("kill @e[tag=monstruo]"));
        step(140, () -> command("tp @e[tag=poli] %d %d %d".formatted(o.getX() + 36, o.getY(), o.getZ())));
        step(5, () -> command("tp @e[tag=poli] %d %d %d".formatted(o.getX() + 36, o.getY(), o.getZ())));
        step(10, () -> command("item replace entity @a hotbar.1 with strikearsenal:ak47"));
        step(30, () -> CLIENT.add("slot 1"));
        step(5, () -> goTo(spot.x + 3, spot.y, spot.z - 5, 180, 0));
        step(10, () -> CLIENT.add("fire on"));
        step(5, () -> CLIENT.add("fire off"));
        for (int i = 20; i < 28; i++) {
            int n = i;
            step(20, () -> report(n, dealer, officer));
        }
        step(20, () -> log("fin"));
    }

    private UUID tagged(String tag) {
        for (Entity e : player.level().getAllEntities()) {
            if (e.entityTags().contains(tag)) return e.getUUID();
        }
        return null;
    }

    private String items() {
        StringBuilder all = new StringBuilder();
        for (ItemStack stack : player.getInventory()) {
            if (!stack.isEmpty()) all.append(stack).append(' ');
        }
        return all.toString();
    }

    private void report(int n, UUID[] dealer, UUID[] officer) {
        Entity monster = null;
        for (Entity e : player.level().getAllEntities()) {
            if (e.entityTags().contains("monstruo")) monster = e;
        }
        Villager d = villager(dealer[0]);
        Villager p = villager(officer[0]);
        log("{}: camello {} lleva {} | monstruo {} | policia a {} del camello", n, d == null ? "muerto" : d.blockPosition().toShortString(),
                d == null ? "-" : d.getMainHandItem() + " daño=" + d.getMainHandItem().getDamageValue(),
                monster instanceof net.minecraft.world.entity.LivingEntity l ? l.getHealth() : "no hay",
                d == null || p == null ? "?" : String.format("%.1f", p.distanceTo(d)));
    }

    /** Hueco del arma en el menú del Dealer: el último antes del inventario del jugador. */
    private int es() {
        return player.containerMenu.slots.size() - 37;
    }

    private void shift(String id) {
        for (int i = es() + 1; i < player.containerMenu.slots.size(); i++) {
            if (BuiltInRegistries.ITEM.getKey(player.containerMenu.getSlot(i).getItem().getItem()).toString().equals(id)) {
                player.containerMenu.quickMoveStack(player, i);
            }
        }
        player.containerMenu.broadcastChanges();
    }

    private void now(Step... first) {
        for (int i = first.length - 1; i >= 0; i--) {
            steps.addFirst(first[i]);
        }
    }

    private void clickDealer(UUID[] id, String shot, Runnable inMenu) {
        now(new Step(6, () -> face(villager(id[0]), 1.8)),
                new Step(4, () -> CLIENT.add("use on")),
                new Step(12, () -> CLIENT.add("use off")),
                new Step(12, () -> {
                    log("{}: menu {}", shot, player.containerMenu.getClass().getSimpleName());
                    inMenu.run();
                }),
                new Step(8, () -> CLIENT.add("shot " + shot)),
                new Step(10, () -> CLIENT.add("close")));
    }

    private void behind(UUID[] id, String shot) {
        Vec3 at = villager(id[0]).position();
        now(new Step(12, () -> goTo(at.x - 2, at.y, at.z + 0.6, -105, 10)), new Step(8, () -> CLIENT.add("shot " + shot)));
    }

    private Villager villager(UUID id) {
        return (Villager) player.level().getEntity(id);
    }

    /** Va a la tienda y espera a que esté cargada (el jugador, sin gravedad, donde el tendero). */
    private void enter(Villager target) {
        Vec3 at = target.position();
        step(80, () -> goTo(at.x, at.y, at.z, 0, 0));
    }

    /** Se pone delante del aldeano y hace clic derecho de verdad (la tecla de usar del cliente); captura antes y después. */
    private void click(UUID id, String shot) {
        step(6, () -> face(villager(id), 1.8));
        step(2, () -> CLIENT.add("shot " + shot));
        step(6, () -> face(villager(id), 1.8));
        step(2, () -> CLIENT.add("use on"));
        step(15, () -> CLIENT.add("use off"));
        step(1, () -> log("{}: menu del servidor {}, comerciando {}", shot, player.containerMenu.getClass().getSimpleName(), villager(id).isTrading()));
        step(5, () -> CLIENT.add("log"));
        step(5, () -> CLIENT.add("shot " + shot + "_clic"));
        step(10, () -> CLIENT.add("close"));
    }

    /** Contrata a un tendero con el contrato de Dealer y comprueba que abre su menú, sigue vendiendo (agachado) y no sale de la tienda. */
    private void recruit(Villager target) {
        UUID id = target.getUUID();
        enter(target);
        step(5, () -> command("data merge entity " + id + " {\"fabric:attachments\":{\"trapicheo:dealer_look\":\"earring\"}}"));
        step(5, () -> command("item replace entity @a hotbar.0 with trapicheo:dealer_contract[trapicheo:dealer_cut=60]"));
        step(5, () -> CLIENT.add("slot 0"));
        click(id, "contrato");
        step(5, () -> command("clear @a"));
        click(id, "dealer");
        step(5, () -> CLIENT.add("sneak on"));
        click(id, "dealer_agachado");
        step(5, () -> CLIENT.add("sneak off"));
        Vec3 shop = target.position();
        step(20, () -> goTo(shop.x, shop.y + 40, shop.z, 0, 90));
        step(1, () -> command("gamerule minecraft:advance_time true"));
        step(14100, () -> command("tick sprint 14000"));
        step(5, () -> check("de noche"));
        step(5, () -> log("contratado: {} a {} bloques de su sitio, {} tratos", profession(villager(id)),
                villager(id).position().distanceTo(homes.get(id)), villager(id).getOffers().size()));
        step(5, () -> command("gamerule minecraft:advance_time false"));
        step(20, () -> command("time set noon"));
        enter(target);
        step(6, () -> face(villager(id), 1.8));
        step(10, () -> CLIENT.add("shot dealer_despues"));
    }

    /** Compra como un jugador: pone los billetes con el botón del trato y recoge el resultado. */
    private void buy(String id) {
        if (!(player.containerMenu instanceof MerchantMenu menu)) {
            log("no hay pantalla de tratos");
            return;
        }
        for (int i = 0; i < menu.getOffers().size(); i++) {
            MerchantOffer offer = menu.getOffers().get(i);
            if (!BuiltInRegistries.ITEM.getKey(offer.getResult().getItem()).toString().equals(id)) continue;
            player.getInventory().add(offer.getCostA().copy());
            player.getInventory().add(offer.getCostB().copy());
            menu.setSelectionHint(i);
            menu.tryMoveItems(i);
            menu.quickMoveStack(player, 2);
            menu.broadcastChanges();
            ItemStack got = ItemStack.EMPTY;
            for (ItemStack stack : player.getInventory()) {
                if (BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(Identifier.parse(id))) got = stack;
            }
            log("compra {} por {} + {}: {} {} agotado={}", id, offer.getCostA(), offer.getCostB(), got, got.getComponentsPatch(), offer.isOutOfStock());
            return;
        }
        log("no vende {}", id);
    }

    private int slotOf(String id) {
        for (int i = 0; i < 9; i++) {
            if (BuiltInRegistries.ITEM.getKey(player.getInventory().getItem(i).getItem()).equals(Identifier.parse(id))) return i;
        }
        return 0;
    }

    private void check(String when) {
        int ok = 0;
        int missing = 0;
        for (Map.Entry<UUID, String> e : professions.entrySet()) {
            if (!(player.level().getEntity(e.getKey()) instanceof Villager v)) {
                missing++;
            } else if (!profession(v).equals(e.getValue()) || v.getOffers().isEmpty()) {
                log("MAL {}: {} era {} tratos={}", when, profession(v), e.getValue(), v.getOffers().size());
            } else {
                ok++;
                if (v.position().distanceTo(homes.get(e.getKey())) > 6) log("lejos de casa {}: {}", when, v.position().distanceTo(homes.get(e.getKey())));
                if (e.getValue().equals("trapicheo:gunsmith")) {
                    log("tendero {}: {} tratos, {} agotados", when, v.getOffers().size(), v.getOffers().stream().filter(MerchantOffer::isOutOfStock).count());
                }
            }
        }
        log("{}: {} con su oficio, {} sin cargar, de {}", when, ok, missing, professions.size());
    }
}
