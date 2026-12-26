package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.client.npc.DialogueScreen;
import dev.itzgamesgd.rpgmod.client.quest.ObjectiveHud;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import dev.itzgamesgd.rpgmod.zone.ZoneModule;
import dev.itzgamesgd.rpgmod.zone.dungeon.DungeonRun;
import dev.itzgamesgd.rpgmod.zone.dungeon.Dungeons;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Decision 0070 in a real new 'RPG' world: the goblin in the ruins that no blow gets through to, waking up at the guild,
 * and both nights in the forest village beside its people. Opt-in with {@code -Drpgmod.nightview=true}; with
 * {@code -Drpgmod.nightview.part=ruins} or {@code village} only that half.
 */
public final class NightViewClientTest implements FabricClientGameTest {
    private ClientGameTestContext context;
    private TestDedicatedServerContext server;
    private TestDedicatedServerConnection connection;
    private int shot = 1;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.nightview")) {
            System.out.println("RPG_NIGHTVIEW_SKIPPED (set -Drpgmod.nightview=true to run)");
            return;
        }
        this.context = context;
        String part = System.getProperty("rpgmod.nightview.part", "");
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext started = RpgWorldView.create(context, "normal"); TestDedicatedServerConnection joined = started.connect()) {
            server = started;
            connection = joined;
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            server.runOnServer(s -> {
                for (String command : new String[] {"time set 6000", "weather clear", "execute as @a run rpgmod class choose swordsman"}) RpgWorldView.command(s, command);
                QuestSkips.to(player(s), "undercroft", 1);
                GearModule.smithing().set(player(s), new WeaponState(3, false));
                player(s).setGameMode(GameType.SURVIVAL);
            });
            // The news of all that was skipped, one after the other.
            context.waitTicks(20 * 40);
            if (!part.equals("village")) ruins();
            if (!part.equals("ruins")) village();
            System.out.println("RPG_NIGHTVIEW_COMPLETE");
        }
    }

    // ---- the ruins

    private void ruins() {
        PlaceLookup.Anchor ground = anchor("forest_hunting");
        RpgWorldView.go(server, connection, ground.column(14, 39), 0, ground.yaw(-90), 2);
        server.runOnServer(s -> ZoneModule.dungeons().enter(player(s), "goblin_undercroft", false));
        context.waitFor(c -> c.gui.screen() == null && c.level.dimension() == Dungeons.DIMENSION, RpgWorldView.CHUNK_TIMEOUT);
        room(1, 6);
        for (int wave = 0; wave < 2; wave++) {
            until("a wave", 100, () -> server.computeOnServer(s -> !run(s).mobs().isEmpty()));
            context.waitTicks(4);
            server.runOnServer(s -> run(s).slay(player(s).level()));
            context.waitTicks(8);
        }
        room(2, 8);
        until("he is there", 100, () -> server.computeOnServer(s -> !run(s).mobs().isEmpty()));
        face(this::foes);
        context.waitTicks(20);
        picture("stoneclad");
        int began = tick();
        double farthest = 0;
        while (alive()) {
            near(foes(), 2.4);
            face(this::foes);
            context.getInput().pressKey(options -> options.keyAttack);
            context.waitTicks(3);
            if (tick() - began < 60) picture("no-use");
            farthest = Math.max(farthest, away(foes()));
            context.waitTicks(14);
            if (tick() - began > 20 * 120) throw new AssertionError("whoever stands before him should fall");
        }
        say("he took " + (tick() - began) / 20 + " seconds, has " + server.computeOnServer(s -> run(s).mobs().stream().map(mob -> ((LivingEntity) mob).getHealth()).toList()) + ", and pushed the player up to " + farthest + " away");
        context.waitTicks(20);
        picture("fell");
        context.runOnClient(c -> c.player.respawn());
        until("they wake", 100, () -> alive() && stage().equals("undercroft 2"));
        context.waitTicks(20);
        picture("wakes");
        looks(anchor("plains_town").yaw(90));
        PlaceLookup.Anchor town = anchor("plains_town");
        BlockPos spot = town.column(-23, 24);
        if (server.computeOnServer(s -> Math.hypot(player(s).getX() - spot.getX() - 0.5, player(s).getZ() - spot.getZ() - 0.5)) > 2) throw new AssertionError("they wake somewhere else");
        dialogue("clerk", 3);
        RpgWorldView.go(server, connection, town.column(-47, -6), 0, town.yaw(90), 2);
        context.waitTicks(60);
        context.getInput().pressKey(options -> options.keyUse);
        dialogue("smith", 4);
        until("the village is next", 100, () -> stage().equals("village_nights 0"));
    }

    private void room(int room, int before) {
        server.runOnServer(s -> {
            BlockPos at = run(s).middle(room).south(before);
            player(s).teleportTo(player(s).level(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), 180, 0, true);
        });
    }

    private static DungeonRun run(MinecraftServer s) {
        return ZoneModule.dungeons().run(player(s)).orElseThrow();
    }

    // ---- the village

    private void village() {
        server.runOnServer(s -> QuestSkips.to(player(s), "village_nights", 0));
        go(0, 22, 180);
        until("its people are there", 200, () -> server.computeOnServer(s -> NpcModule.defences().people("forest_village").size()) == 6);
        context.waitTicks(60);
        picture("posts-south");
        go(0, -20, 0);
        context.waitTicks(20);
        picture("posts-north");
        chief("asks", 3);
        until("it begins", 200, () -> phase().equals("BEGINS"));
        context.waitTicks(20);
        picture("begins");
        until("it is dark", 200, () -> phase().equals("WAITS"));
        context.waitTicks(10);
        picture("night");
        // Falls once, and goes on after that.
        until("they come", 200, () -> phase().equals("FIGHT"));
        context.waitTicks(20);
        picture("south");
        // They are still at the gate, and nobody is sent out there.
        BlockPos middle = anchor("forest_village").column(0, 0);
        double off = context.computeOnClient(c -> ObjectiveHud.INSTANCE.shown().map(view -> Math.hypot(view.x() - middle.getX(), view.z() - middle.getZ())).orElse(999.0));
        if (off > 3) throw new AssertionError("the arrow points " + off + " from the middle of the village");
        comeIn("first");
        server.runOnServer(s -> player(s).kill(player(s).level()));
        context.waitTicks(30);
        context.runOnClient(c -> c.player.respawn());
        until("they get up", 100, this::alive);
        context.waitTicks(30);
        picture("gets-up");
        looks(anchor("forest_village").yaw(0));
        if (phase().equals("FIGHT")) throw new AssertionError("it should begin once more");
        fight("first");
        until("the quest goes on", 400, () -> stage().equals("village_nights 2"));
        context.waitTicks(60);
        picture("morning");
        go(-2, -8, 180);
        chief("morning", 3);
        until("the smith is next", 100, () -> stage().equals("village_nights 3"));
        server.runOnServer(s -> GearModule.smithing().set(player(s), new WeaponState(6, false)));
        until("back to the chief", 100, () -> stage().equals("village_nights 4"));
        chief("back", 2);
        fight("second");
        until("the quest goes on", 400, () -> stage().equals("village_nights 6"));
        go(-2, -8, 180);
        chief("thanks", 3);
        until("that is it", 100, () -> !stage().startsWith("village_nights"));
        context.waitTicks(60);
        picture("paid");
    }

    /** Nobody goes out to them: all of them are to come in by themselves. */
    private void comeIn(String night) {
        BlockPos middle = anchor("forest_village").column(0, 0);
        List<Long> far = List.of();
        int began = tick();
        while (tick() - began < 400) {
            far = server.computeOnServer(s -> foes(s).map(foe -> Math.round(Math.hypot(foe.getX() - middle.getX(), foe.getZ() - middle.getZ()))).toList());
            say("in the " + night + " night they are " + far + " from the middle after " + (tick() - began) / 20 + " seconds");
            if (far.stream().allMatch(at -> at < 26)) return;
            context.waitTicks(40);
        }
        throw new AssertionError("they do not come in: " + far);
    }

    /** Hits what is nearest, no faster than one does by hand. The game's own regeneration and the brews are not used. */
    private void fight(String night) {
        until(night + " begins", 600, () -> phase().equals("FIGHT"));
        int began = tick();
        double least = 20;
        int blows = 0;
        int seen = 0;
        BlockPos middle = anchor("forest_village").column(0, 0);
        double farthest = 0;
        String wave = "";
        while (!phase().equals("WON")) {
            if (!alive()) throw new AssertionError("fell in the " + night + " night after " + (tick() - began) / 20 + " seconds");
            if (!phase().equals("FIGHT")) {
                context.waitTicks(4);
                continue;
            }
            farthest = Math.max(farthest, server.computeOnServer(s -> fights(s).map(who -> Math.hypot(who.getX() - middle.getX(), who.getZ() - middle.getZ())).orElse(0.0)));
            String now = server.computeOnServer(s -> NpcModule.townsfolk().words(player(s)).map(Object::toString).orElse(""));
            if (now.contains("patrol_captain") && !now.equals(wave)) {
                wave = now;
                seen = 0;
                context.waitTicks(10);
                picture(night + "-called");
                aside(night);
            }
            // Goes there on foot as far as time is concerned: they come towards each other.
            if (away(foes()) > 12) {
                context.waitTicks(20);
                if (away(foes()) > 12) beside(foes(), 9);
                continue;
            }
            near(foes(), 2.2);
            face(this::foes);
            context.getInput().pressKey(options -> options.keyAttack);
            blows++;
            context.waitTicks(6);
            if (seen++ % 4 == 1 && seen < 14) {
                watch();
                picture(night + "-fight");
            }
            context.waitTicks(10);
            least = Math.min(least, server.computeOnServer(s -> (double) player(s).getHealth() / player(s).getMaxHealth()));
            if (tick() - began > 20 * 400) throw new AssertionError("it takes too long: " + server.computeOnServer(s -> foes(s).toString()));
        }
        say("the " + night + " night took " + (tick() - began) / 20 + " seconds and " + blows + " blows, the player had at least " + Math.round(least * 100) + "% of their health");
        say("in the " + night + " night its people fought at most " + Math.round(farthest) + " blocks from the middle");
        if (farthest > 24) throw new AssertionError("its people fight at the gates");
        context.waitTicks(20);
        picture(night + "-won");
    }

    /** Stands beside the first of the people who has come to blows, and lets them be for a while. */
    private void aside(String night) {
        // Every wave comes in by itself, whichever way it comes.
        int began = tick();
        while (server.computeOnServer(s -> fights(s).isEmpty()) && away(foes()) > 6) {
            context.waitTicks(10);
            if (tick() - began > 20 * 30) throw new AssertionError("they do not come in: " + server.computeOnServer(s -> foes(s).map(Goblin::position).toList()));
        }
        say("in the " + night + " night a wave was there after " + (tick() - began) / 20 + " seconds");
        for (int i = 0; i < 5 && phase().equals("FIGHT"); i++) {
            server.runOnServer(s -> fights(s).ifPresent(who -> {
                // From the side of both of them.
                Goblin foe = foes(s).min((a, b) -> Double.compare(a.distanceToSqr(who), b.distanceToSqr(who))).orElseThrow();
                Vec3 between = who.position().add(foe.position()).scale(0.5);
                Vec3 side = foe.position().subtract(who.position()).multiply(1, 0, 1).normalize().yRot((float) Math.PI / 2).scale(4);
                for (Vec3 off : new Vec3[] {side, side.reverse()}) {
                    Vec3 at = between.add(off);
                    int y = player(s).level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(at.x), (int) Math.floor(at.z));
                    if (Math.abs(y - who.getY()) > 1) continue;
                    player(s).teleportTo(player(s).level(), at.x, y, at.z, Set.of(), (float) Math.toDegrees(Math.atan2(off.x, -off.z)), 6, true);
                    return;
                }
            }));
            context.waitTicks(3);
            picture(night + "-people");
            context.waitTicks(11);
        }
    }

    /** One of the people with an enemy before them. */
    private static Optional<Mannequin> fights(MinecraftServer s) {
        return NpcModule.defences().people("forest_village").values().stream().filter(who -> foes(s).anyMatch(foe -> foe.distanceTo(who) < 2.6)).findFirst();
    }

    /** Steps back a little, to where the nearest of the people can be seen at work. */
    private void watch() {
        server.runOnServer(s -> NpcModule.defences().people("forest_village").values().stream()
                .min((a, b) -> Double.compare(a.distanceToSqr(player(s)), b.distanceToSqr(player(s)))).ifPresent(who -> {
                    Vec3 off = player(s).position().subtract(who.position()).multiply(1, 0, 1);
                    Vec3 at = who.position().add((off.length() < 0.1 ? new Vec3(1, 0, 0) : off.normalize()).scale(4.5));
                    int y = player(s).level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(at.x), (int) Math.floor(at.z));
                    if (Math.abs(y - who.getY()) > 1) return;
                    float yaw = (float) Math.toDegrees(Math.atan2(-(who.getX() - at.x), who.getZ() - at.z));
                    player(s).teleportTo(player(s).level(), at.x, y, at.z, Set.of(), yaw, 8, true);
                }));
        context.waitTicks(2);
    }

    private void chief(String what, int pages) {
        go(-2, -8, 180);
        context.waitTicks(20);
        context.getInput().pressKey(options -> options.keyUse);
        dialogue("chief-" + what, pages);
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

    /** Whoever gets up again looks where the file says. */
    private void looks(float yaw) {
        float is = context.computeOnClient(c -> c.player.getYRot());
        if (Math.abs(Mth.wrapDegrees(is - yaw)) > 5) throw new AssertionError("they look towards " + Mth.wrapDegrees(is) + " and not " + Mth.wrapDegrees(yaw) + ", the server has " + server.computeOnServer(s -> player(s).getYRot()));
    }

    private void go(int x, int z, float yaw) {
        PlaceLookup.Anchor village = anchor("forest_village");
        RpgWorldView.go(server, connection, village.column(x, z), 0, village.yaw(yaw), 4);
    }

    private PlaceLookup.Anchor anchor(String place) {
        return server.computeOnServer(s -> new RpgWorld().anchor(s, place).orElseThrow());
    }

    /** Where the nearest enemy is, or nothing. */
    private double[] foes() {
        return server.computeOnServer(s -> foes(s).min((a, b) -> Double.compare(a.distanceToSqr(player(s)), b.distanceToSqr(player(s))))
                .map(foe -> new double[] {foe.getX(), foe.getY(), foe.getZ()}).orElse(null));
    }

    private static Stream<Goblin> foes(MinecraftServer s) {
        return player(s).level().getEntitiesOfClass(Goblin.class, player(s).getBoundingBox().inflate(120), goblin -> goblin.isAlive() && (goblin.storms() || goblin.kind() == Goblin.Kind.STONECLAD)).stream();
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
        return server.computeOnServer(s -> NpcModule.defences().phase(player(s)).orElse(""));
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
        context.takeScreenshot("nightview-%02d-%s".formatted(shot++, what));
    }

    private void say(String what) {
        System.out.println("RPG_NIGHTVIEW " + what);
    }

    private void until(String what, int most, BooleanSupplier done) {
        for (int i = 0; i < most; i += 2) {
            if (done.getAsBoolean()) return;
            context.waitTicks(2);
        }
        throw new AssertionError(what + ": not within " + most / 20 + " seconds, in " + phase() + ", at " + stage());
    }
}
