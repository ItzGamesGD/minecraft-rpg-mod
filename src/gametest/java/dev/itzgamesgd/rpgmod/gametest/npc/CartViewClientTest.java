package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.client.npc.DialogueScreen;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.npc.Npcs;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.stream.StreamSupport;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Decision 0071 in a real new 'RPG' world: beside the merchant's cart from the forest village to the kingdom, and after
 * the splinters to the bandits' hideout. Opt-in with {@code -Drpgmod.cartview=true}; with
 * {@code -Drpgmod.cartview.part=ride} or {@code hideout} only that half.
 */
public final class CartViewClientTest implements FabricClientGameTest {
    private ClientGameTestContext context;
    private TestDedicatedServerContext server;
    private TestDedicatedServerConnection connection;
    private int shot = 1;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.cartview")) {
            System.out.println("RPG_CARTVIEW_SKIPPED (set -Drpgmod.cartview=true to run)");
            return;
        }
        this.context = context;
        String part = System.getProperty("rpgmod.cartview.part", "");
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext started = RpgWorldView.create(context, "normal"); TestDedicatedServerConnection joined = started.connect()) {
            server = started;
            connection = joined;
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            server.runOnServer(s -> {
                for (String command : new String[] {"time set 6000", "weather clear", "execute as @a run rpgmod class choose swordsman", "rpgmod level set @a " + (part.equals("hideout") ? 8 : 7)}) RpgWorldView.command(s, command);
                QuestSkips.to(player(s), "merchant_road", part.equals("hideout") ? 4 : 0);
                GearModule.smithing().set(player(s), new WeaponState(6, false));
                player(s).setGameMode(GameType.SURVIVAL);
            });
            // The news of all that was skipped, one after the other.
            context.waitTicks(20 * 40);
            if (!part.equals("hideout")) ride();
            if (!part.equals("ride")) hideout();
            System.out.println("RPG_CARTVIEW_COMPLETE");
        }
    }

    // ---- the ride

    private void ride() {
        PlaceLookup.Anchor market = anchor("plains_town");
        RpgWorldView.go(server, connection, market.column(3, 63), 0, market.yaw(-90), 4);
        context.waitTicks(100);
        if (server.computeOnServer(s -> !merchants(s).isEmpty())) throw new AssertionError("the merchant is not there yet");
        PlaceLookup.Anchor village = anchor("forest_village");
        RpgWorldView.go(server, connection, village.column(-2, -8), 0, village.yaw(180), 4);
        dialogue("chief", 3);
        until("the cart is next", 100, () -> stage().equals("merchant_road 1"));
        BlockPos waits = road(492);
        RpgWorldView.go(server, connection, waits.offset(7, 0, 15), 0, 155, 4);
        until("it waits", 200, () -> server.computeOnServer(s -> !drivers(s).isEmpty()));
        context.waitTicks(40);
        picture("waits");
        spot(5, 3);
        until("it begins", 100, () -> phase().equals("GREETS"));
        context.waitTicks(30);
        picture("greets");
        until("it sets off", 600, () -> phase().equals("ROLLS"));
        int began = tick();
        along("way", "FIGHT");
        fight("first");
        along("half", "FIGHT");
        fight("second");
        along("last", "");
        say("the ride took " + (tick() - began) / 20 + " seconds");
        until("the quest goes on", 200, () -> stage().equals("merchant_road 2"));
        until("the cart stands there", 200, () -> server.computeOnServer(s -> !drivers(s).isEmpty()));
        context.waitTicks(10);
        picture("arrives");
        dialogue("merchant", 3);
        if (server.computeOnServer(s -> merchants(s).size()) != 1) throw new AssertionError("the merchant is there from now on, once");
        until("the clerk is next", 100, () -> stage().equals("merchant_road 3"));
        picture("market");
        PlaceLookup.Anchor town = anchor("plains_town");
        RpgWorldView.go(server, connection, town.column(-23, 24), 0, town.yaw(90), 2);
        context.waitTicks(20);
        context.getInput().pressKey(options -> options.keyUse);
        dialogue("clerk", 3);
        until("the smith is next", 100, () -> stage().equals("merchant_road 4"));
    }

    /** One of the potions they carry. */
    private static boolean drink(ServerPlayer player) {
        for (ItemStack stack : player.getInventory()) {
            if (!stack.is(Items.POTION)) continue;
            stack.finishUsingItem(player.level(), player);
            return true;
        }
        return false;
    }

    /** The shortest way on foot not far from the straight one: one block up and three down at a time. */
    private static String way(ServerLevel level, BlockPos from, BlockPos to) {
        double length = Math.hypot(to.getX() - from.getX(), to.getZ() - from.getZ());
        double ax = (to.getX() - from.getX()) / length, az = (to.getZ() - from.getZ()) / length;
        Map<Long, Double> best = new HashMap<>();
        PriorityQueue<Map.Entry<Long, Double>> open = new PriorityQueue<>(Map.Entry.comparingByValue());
        best.put(BlockPos.asLong(from.getX(), 0, from.getZ()), 0.0);
        open.add(Map.entry(BlockPos.asLong(from.getX(), 0, from.getZ()), 0.0));
        Map<Long, Integer> heights = new HashMap<>();
        int ledges = 0, last = height(level, heights, from.getX(), from.getZ());
        for (int i = 1; i < length; i++) {
            int here = height(level, heights, (int) Math.round(from.getX() + ax * i), (int) Math.round(from.getZ() + az * i));
            if (here - last > 1 || last - here > 3) ledges++;
            last = here;
        }
        while (!open.isEmpty()) {
            var next = open.poll();
            int x = BlockPos.getX(next.getKey()), z = BlockPos.getZ(next.getKey());
            if (next.getValue() > best.get(next.getKey())) continue;
            if (Math.hypot(x - to.getX(), z - to.getZ()) < 2) return String.format("is %.0f blocks on foot, %.0f straight on, with %d places where that is too steep", next.getValue(), length, ledges);
            int y = height(level, heights, x, z);
            for (Direction side : Direction.Plane.HORIZONTAL) {
                int nx = x + side.getStepX(), nz = z + side.getStepZ();
                double along = (nx - from.getX()) * ax + (nz - from.getZ()) * az, off = Math.abs((nx - from.getX()) * az - (nz - from.getZ()) * ax);
                if (off > 30 || along < -20 || along > length + 5) continue;
                int up = height(level, heights, nx, nz) - y;
                if (up > 1 || up < -3) continue;
                long key = BlockPos.asLong(nx, 0, nz);
                double cost = next.getValue() + 1;
                if (cost >= best.getOrDefault(key, Double.MAX_VALUE)) continue;
                best.put(key, cost);
                open.add(Map.entry(key, cost));
            }
        }
        return "none, " + ledges + " places are too steep straight on";
    }

    private static int height(ServerLevel level, Map<Long, Integer> known, int x, int z) {
        return known.computeIfAbsent(BlockPos.asLong(x, 0, z), key -> {
            level.getChunk(x >> 4, z >> 4);
            return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        });
    }

    private static List<Mannequin> merchants(MinecraftServer s) {
        return player(s).level().getEntitiesOfClass(Mannequin.class, player(s).getBoundingBox().inflate(24), one -> Npcs.idOf(one).filter("merchant"::equals).isPresent());
    }

    private static List<Entity> drivers(MinecraftServer s) {
        return player(s).level().getEntities(player(s), player(s).getBoundingBox().inflate(60), one -> one instanceof Horse && !one.shouldBeSaved());
    }

    private BlockPos road(int at) {
        return server.computeOnServer(s -> new RpgWorld().column(s, "forest_road", at, 0).orElseThrow());
    }

    /** Stands that far to the right of the horse and that far before it, and looks at the cart. */
    private void spot(double side, double ahead) {
        server.runOnServer(s -> horse(s).ifPresent(horse -> {
            Vec3 way = Vec3.directionFromRotation(0, horse.getYRot());
            Vec3 cart = horse.position().subtract(way.scale(2.5));
            Vec3 at = horse.position().add(way.scale(ahead)).add(-way.z * side, 0, way.x * side);
            int y = player(s).level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(at.x), (int) Math.floor(at.z));
            player(s).teleportTo(player(s).level(), at.x, y, at.z, Set.of(), (float) Math.toDegrees(Math.atan2(at.x - cart.x, cart.z - at.z)), 6, true);
        }));
        context.waitTicks(3);
    }

    private static Optional<Entity> horse(MinecraftServer s) {
        return NpcModule.escorts().horse(player(s)).or(() -> drivers(s).stream().filter(one -> one instanceof LivingEntity).findFirst());
    }

    /** Goes along beside it until the next attack, or its end. */
    private void along(String what, String until) {
        double[][] views = {{4.5, 3}, {-4.5, 1}, {3, -7}, {5.5, 0}};
        for (int i = 0; i < 60 && !phase().equals(until); i++) {
            spot(views[i % 4][0], views[i % 4][1]);
            if (i < 12) picture(what);
            for (int j = 0; j < 4 && !phase().equals(until); j++) context.waitTicks(10);
        }
        if (!phase().equals(until)) throw new AssertionError("it never gets there, it is " + phase());
    }

    /** Hits what is nearest, no faster than one does by hand. */
    private void fight(String which) {
        int began = tick();
        double least = 20;
        int most = 0, blows = 0;
        boolean stolen = false;
        context.waitTicks(10);
        spot(3, -6);
        picture(which + "-begins");
        while (phase().equals("FIGHT")) {
            if (!alive()) throw new AssertionError("fell in the " + which + " attack");
            most = Math.max(most, server.computeOnServer(s -> NpcModule.escorts().blows(player(s))));
            boolean thief = server.computeOnServer(s -> player(s).level().getEntitiesOfClass(Goblin.class, player(s).getBoundingBox().inflate(40), one -> one.getMainHandItem().is(Items.AMETHYST_BLOCK)).stream()
                    .peek(one -> one.level().getServer().execute(() -> player(s).lookAt(EntityAnchorArgument.Anchor.EYES, one.getEyePosition()))).findFirst().isPresent());
            if (thief && !stolen) {
                stolen = true;
                for (int i = 0; i < 3; i++) {
                    context.waitTicks(8);
                    picture(which + "-thief");
                }
            }
            if (foes() == null) {
                context.waitTicks(5);
                continue;
            }
            if (away(foes()) > 9) {
                context.waitTicks(20);
                if (away(foes()) > 9) beside(foes(), 6);
                continue;
            }
            near(foes(), 2.2);
            face(this::foes);
            context.getInput().pressKey(options -> options.keyAttack);
            if (blows++ % 3 == 1) {
                context.waitTicks(3);
                picture(which + "-fight");
            }
            context.waitTicks(14);
            least = Math.min(least, server.computeOnServer(s -> (double) player(s).getHealth() / player(s).getMaxHealth()));
            if (tick() - began > 20 * 240) throw new AssertionError("it takes too long: " + server.computeOnServer(s -> foes(s).toList().toString()));
        }
        say("the " + which + " attack took " + (tick() - began) / 20 + " seconds and " + blows + " blows, the player had at least " + Math.round(least * 100) + "% of their health, the cart took " + most);
        if (!phase().equals("ROLLS")) throw new AssertionError("the cart did not hold: " + phase());
        context.waitTicks(10);
        picture(which + "-won");
    }

    // ---- the hideout

    private void hideout() {
        server.runOnServer(s -> GearModule.smithing().set(player(s), new WeaponState(7, false)));
        until("the splinters are next", 100, () -> stage().equals("merchant_road 5"));
        BlockPos begins = road(616);
        PlaceLookup.Anchor place = anchor("forest_hideout");
        BlockPos middle = place.column(0, 0);
        String way = server.computeOnServer(s -> way(player(s).level(), begins, place.column(0, 34)));
        say("the way to the hideout " + way);
        if (way.startsWith("none")) throw new AssertionError("nobody can walk there");
        float there = (float) Math.toDegrees(Math.atan2(begins.getX() - middle.getX(), middle.getZ() - begins.getZ()));
        // From the road, as someone who comes from the kingdom (decision 0079).
        for (int at : new int[] {664, 640, 622}) {
            BlockPos on = road(at), next = road(at - 16);
            RpgWorldView.go(server, connection, on, 0, (float) Math.toDegrees(Math.atan2(on.getX() - next.getX(), next.getZ() - on.getZ())), 6);
            context.waitTicks(60);
            picture("traces-road");
            long seen = context.computeOnClient(c -> StreamSupport.stream(c.level.entitiesForRendering().spliterator(), false).filter(one -> one instanceof Display.BlockDisplay && one.isCurrentlyGlowing()).count());
            say(seen + " splinters can be seen at " + at + " of the road");
            if (seen < 4) throw new AssertionError("nothing leads on at " + at);
        }
        for (double t : new double[] {0.25, 0.5, 0.7}) {
            BlockPos on = BlockPos.containing(begins.getX() + (middle.getX() - begins.getX()) * t, 0, begins.getZ() + (middle.getZ() - begins.getZ()) * t);
            RpgWorldView.go(server, connection, on, 0, there, 12);
            context.waitTicks(40);
            picture("traces");
        }
        look(place, 0, 36, 180, "gate");
        until("they are there", 200, () -> stage().equals("merchant_road 6"));
        clear("gate");
        look(place, -4, 12, 120, "tents");
        clear("tents");
        look(place, 0, -7, 180, "den");
        clear("den");
        look(place, 5, 11, 215, "loot");
        clear("loot");
        until("the deputy is down", 100, () -> stage().equals("merchant_road 7"));
        // Under the rock, so not simply on top of everything.
        server.runOnServer(s -> {
            BlockPos inside = place.column(0, -28), before = place.column(0, -16);
            int floor = player(s).level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, before.getX(), before.getZ());
            player(s).teleportTo(player(s).level(), inside.getX() + 0.5, floor, inside.getZ() + 0.5, Set.of(), place.yaw(180), 22, true);
        });
        context.waitTicks(30);
        picture("hideout-box");
        context.getInput().pressKey(options -> options.keyUse);
        until("the ledger is there", 200, () -> stage().equals("merchant_road 8"));
        context.waitTicks(20);
        picture("ledger");
        PlaceLookup.Anchor town = anchor("plains_town");
        RpgWorldView.go(server, connection, town.column(-23, 24), 0, town.yaw(90), 2);
        context.waitTicks(80);
        context.getInput().pressKey(options -> options.keyUse);
        dialogue("report", 3);
        until("that is it", 100, () -> !stage().startsWith("merchant_road"));
        context.waitTicks(60);
        picture("paid");
        // Once more from above, with nobody there.
        server.runOnServer(s -> player(s).setGameMode(GameType.SPECTATOR));
        BlockPos high = place.column(0, 44);
        RpgWorldView.go(server, connection, high, 34, place.yaw(180), 38);
        context.waitTicks(60);
        picture("above");
        server.runOnServer(s -> player(s).setGameMode(GameType.SURVIVAL));
    }

    private void look(PlaceLookup.Anchor place, int x, int z, float yaw, String what) {
        RpgWorldView.go(server, connection, place.column(x, z), 0, place.yaw(yaw), 4);
        context.waitTicks(40);
        picture("hideout-" + what);
    }

    /** Fights whoever is around here, as far as they come. */
    private void clear(String what) {
        int began = tick(), blows = 0, potions = 0;
        double least = 1;
        while (foes() != null && away(foes()) < 13) {
            if (!alive()) throw new AssertionError("fell at the " + what + " after " + (tick() - began) / 20 + " seconds");
            near(foes(), 2.2);
            face(this::foes);
            context.getInput().pressKey(options -> options.keyAttack);
            if (blows++ % 5 == 2) {
                context.waitTicks(3);
                picture("hideout-" + what + "-fight");
            }
            context.waitTicks(14);
            least = Math.min(least, server.computeOnServer(s -> (double) player(s).getHealth() / player(s).getMaxHealth()));
            if (server.computeOnServer(s -> player(s).getHealth() < player(s).getMaxHealth() * 0.4F)) {
                // It neither dodges nor parries, so it gets more of them than anyone carries. How many is what matters.
                server.runOnServer(s -> {
                    if (!drink(player(s))) player(s).heal(8);
                });
                potions++;
                context.waitTicks(16);
            }
            if (tick() - began > 20 * 300) throw new AssertionError("it takes too long: " + server.computeOnServer(s -> foes(s).toList().toString()));
        }
        say("the " + what + " took " + (tick() - began) / 20 + " seconds, " + blows + " blows and " + potions + " potions, the player had at least " + Math.round(least * 100) + "% of their health");
        // Whoever goes on rests first.
        server.runOnServer(s -> player(s).setHealth(player(s).getMaxHealth()));
    }

    private void dialogue(String who, int pages) {
        context.waitFor(c -> c.gui.screen() instanceof DialogueScreen, 400);
        for (int page = 1; page <= pages; page++) {
            context.waitTicks(60);
            picture(who + "-" + page);
            if (page < pages) ScreenClicks.click(context, "다음");
        }
        context.setScreen(() -> null);
        context.waitTicks(10);
    }

    // ---- helpers

    private PlaceLookup.Anchor anchor(String place) {
        return server.computeOnServer(s -> new RpgWorld().anchor(s, place).orElseThrow());
    }

    /** Where the nearest enemy is, or nothing. */
    private double[] foes() {
        return server.computeOnServer(s -> foes(s).min((a, b) -> Double.compare(a.distanceToSqr(player(s)), b.distanceToSqr(player(s))))
                .map(foe -> new double[] {foe.getX(), foe.getY(), foe.getZ()}).orElse(null));
    }

    private static Stream<? extends LivingEntity> foes(MinecraftServer s) {
        if (NpcModule.escorts().phase(player(s)).isPresent()) return NpcModule.escorts().attackers(player(s)).stream();
        return player(s).level().getEntitiesOfClass(Goblin.class, player(s).getBoundingBox().inflate(40), one -> one.isAlive() && !one.kind().goblin()).stream();
    }

    private double away(double[] at) {
        return at == null ? 0 : server.computeOnServer(s -> Math.hypot(player(s).getX() - at[0], player(s).getZ() - at[2]));
    }

    private void near(double[] at, double distance) {
        if (at != null && away(at) > distance + 0.8) beside(at, distance);
    }

    /** That far from there, on the side the player is on. */
    private void beside(double[] at, double distance) {
        if (at == null) return;
        server.runOnServer(s -> {
            Vec3 off = new Vec3(player(s).getX() - at[0], 0, player(s).getZ() - at[2]).normalize().scale(distance);
            player(s).teleportTo(player(s).level(), at[0] + off.x, at[1], at[2] + off.z, Set.of(), player(s).getYRot(), 4, true);
        });
        context.waitTicks(2);
    }

    private void face(Supplier<double[]> where) {
        double[] at = where.get();
        if (at == null) return;
        context.runOnClient(c -> {
            c.player.setYRot((float) Math.toDegrees(Math.atan2(-(at[0] - c.player.getX()), at[2] - c.player.getZ())));
            c.player.setXRot(6);
        });
        context.waitTicks(1);
    }

    private boolean alive() {
        return server.computeOnServer(s -> player(s).isAlive());
    }

    private String phase() {
        return server.computeOnServer(s -> NpcModule.escorts().phase(player(s)).orElse(""));
    }

    private String stage() {
        return server.computeOnServer(s -> QuestModule.quests().current(player(s)).map(now -> now.quest().getPath() + " " + now.index()).orElse(""));
    }

    private int tick() {
        return server.computeOnServer(MinecraftServer::getTickCount);
    }

    private static ServerPlayer player(MinecraftServer s) {
        return RpgWorldView.player(s);
    }

    private void picture(String what) {
        context.runOnClient(c -> c.gui.toastManager().clear());
        context.takeScreenshot("cartview-%02d-%s".formatted(shot++, what));
    }

    private void say(String what) {
        System.out.println("RPG_CARTVIEW " + what);
    }

    private void until(String what, int most, BooleanSupplier done) {
        for (int i = 0; i < most; i += 2) {
            if (done.getAsBoolean()) return;
            context.waitTicks(2);
        }
        throw new AssertionError(what + ": not within " + most / 20 + " seconds, in " + phase() + ", at " + stage());
    }
}
