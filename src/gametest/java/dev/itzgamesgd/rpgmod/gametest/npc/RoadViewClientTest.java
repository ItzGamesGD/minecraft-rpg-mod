package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.moves.MoveLessons;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Decision 0057 in a real new 'RPG' world, on foot from the glade to the village: the young man comes running, goblins
 * after him, turns up again when he was lost, their leader comes and is beaten at the second try, and he leads the way. Opt-in with {@code -Drpgmod.roadview=true}.
 */
public final class RoadViewClientTest implements FabricClientGameTest {
    private static final String ROAD = "forest_road";

    private ClientGameTestContext context;
    private TestDedicatedServerContext server;
    private TestDedicatedServerConnection connection;
    private int shot = 1;
    private int ticks;
    private String heard = "";
    /** How far he has been from the middle of the road, while he leads. */
    private double astray;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.roadview")) {
            System.out.println("RPG_ROADVIEW_SKIPPED (set -Drpgmod.roadview=true to run)");
            return;
        }
        this.context = context;
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext started = RpgWorldView.create(context, "normal");
             TestDedicatedServerConnection joined = started.connect()) {
            server = started;
            connection = joined;
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> {
                c.options.renderDistance().set(8);
                c.options.autoJump().set(true);
            });
            server.runOnServer(s -> {
                for (String command : new String[] {"time set 6000", "weather clear", "execute as @a run rpgmod class choose swordsman"}) RpgWorldView.command(s, command);
                RpgWorldView.player(s).setGameMode(GameType.SURVIVAL);
            });
            context.waitTicks(40);
            expect(0);
            picture("start");

            walk("he comes", 0, 400, () -> man() != null);
            say("he turns up, " + away() + " blocks away, the player at " + along() + " of the road");
            expect(1);
            face();
            picture("comes");
            until("he arrives", 400, () -> server.computeOnServer(s -> NpcModule.scenes().arrived(player(s))));
            face();
            picture("arrives");

            // Off into the woods before it is over: he comes again, wherever that is.
            BlockPos woods = server.computeOnServer(s -> IntStream.range(0, 20).mapToObj(i -> new RpgWorld().column(s, ROAD, 170 + 2 * i, 110).orElseThrow())
                    .filter(at -> onTheGround(s, at)).findFirst().orElseThrow());
            RpgWorldView.go(server, connection, woods, 0, 90, 4);
            context.waitTicks(20);
            until("he comes again in the woods", 400, () -> man() != null && away() < 60);
            say("again in the woods, " + away() + " blocks away");
            face();
            picture("woods");
            until("he arrives in the woods", 500, () -> server.computeOnServer(s -> NpcModule.scenes().arrived(player(s))));
            until("the goblins come", 500, () -> goblins() == 3 && nearest() < 4);
            say("three goblins are there");
            context.waitTicks(10);
            face();
            picture("hides");
            expect(1);
            // Decision 0111: the knight teaches them later; here one backs off.
            if (server.computeOnServer(s -> MoveLessons.knowsAny(PlayerProfiles.of(s).get(player(s).getUUID())))) throw new AssertionError("the moves are open already");
            kill(3);
            context.waitTicks(15);
            expect(2);
            leader(connection);

            // Whoever goes on while he still speaks of the crack is not left alone, and hears the rest.
            RpgWorldView.go(server, connection, road(manAlong() + 38), 0, 0, 4);
            say("the player is " + away() + " blocks ahead of him");
            until("he comes after the player", 300, () -> away() < 14);
            until("he says what to do about it", 300, () -> said().equals("say.rpgmod.young_man.crack.1"));
            say("he leads from " + away() + " blocks away");
            // Someone who stands still is waited for and called.
            until("he waits", 900, () -> said().startsWith("say.rpgmod.young_man.waits"));
            say("he waits " + away() + " blocks away and says " + said());
            face();
            picture("waits");
            // There are goblins by the road, and they may come before he has asked anything: he does not while they are near.
            BooleanSupplier asks = () -> said().equals("say.rpgmod.young_man.from");
            BooleanSupplier warns = () -> said().equals("say.rpgmod.young_man.danger");
            walk("he asks something or sees the goblins", 0, 900, () -> asks.getAsBoolean() || warns.getAsBoolean());
            boolean warned = warns.getAsBoolean();
            if (warned) {
                goblinsOfTheRoad();
                walk("he asks something after the fight", 0, 400, asks);
            }
            // Whoever stops for what he asks on the way answers him.
            face();
            picture("asks");
            StoryPlay play = new StoryPlay(context, server, this::picture);
            play.talkToHim("answers");
            play.close();
            if (!warned) {
                walk("he sees the goblins", 0, 900, warns);
                goblinsOfTheRoad();
            }
            astray = 0;
            walk("the village", 0, 1200, () -> stage() == 4);
            say("the village, he is " + away() + " blocks away, and was up to " + astray + " from the middle of the road");
            // The road is 4 wide.
            if (astray > 2.5) throw new AssertionError("he does not follow the road");
            face();
            picture("village");
            PlaceLookup.Anchor village = server.computeOnServer(s -> new RpgWorld().anchor(s, "forest_village").orElseThrow());
            int potions = potions();
            until("he gives what he promises", 600, () -> stage() == 5);
            say("he has given " + (potions() - potions));
            if (potions() - potions != 2 || !heard.equals("say.rpgmod.young_man.gift")) throw new AssertionError("the potions come as he says so, not with " + heard);
            face();
            picture("gift");
            // After him: nobody is home for someone who stays that far away.
            RpgWorldView.go(server, connection, village.column(0, 36), 0, village.yaw(180), 4);
            BlockPos home = village.column(0, -10);
            until("he gets home", 900, () -> server.computeOnServer(s -> NpcModule.scenes().arrived(player(s)))
                    && man() instanceof Vec3 at && Math.hypot(at.x - home.getX(), at.z - home.getZ()) < 4);
            say("home, " + server.computeOnServer(s -> NpcModule.scenes().figure(player(s)).orElseThrow().position()));
            RpgWorldView.go(server, connection, village.column(1, -5), 0, village.yaw(180), 4);
            context.waitTicks(100);
            face();
            picture("home");
            System.out.println("RPG_ROADVIEW_COMPLETE after " + ticks / 20 + " seconds");
        }
    }

    /** He stops before them, and the player fells them. */
    private void goblinsOfTheRoad() {
        say("he stops at " + manAlong() + " of the road, with " + goblins() + " goblins near");
        if (manAlong() > 262) throw new AssertionError("he runs into the goblins");
        face();
        picture("danger");
        walk("the goblins of the road", 0, 400, () -> nearest() < 4);
        kill(3);
    }

    /** Decision 0058: the leader comes last. Someone who falls to it finds it again, and its end cracks the sword. */
    private void leader(TestDedicatedServerConnection connection) {
        RpgWorldView.go(server, connection, road(110), 0, 0, 4);
        until("the leader comes", 400, () -> boss() != null);
        say("the leader is there, " + bossAway() + " blocks away");
        until("the leader is near", 300, () -> bossAway() < 7);
        faceBoss();
        picture("leader");
        until("the leader strikes", 300, () -> server.computeOnServer(s -> player(s).getHealth() < player(s).getMaxHealth()));
        say("the leader has struck");
        faceBoss();
        picture("leader-fights");
        server.runOnServer(s -> player(s).hurtServer(s.overworld(), s.overworld().damageSources().mobAttack(boss(s).orElseThrow()), 1000));
        context.waitFor(c -> c.gui.screen() instanceof DeathScreen);
        context.runOnClient(c -> c.player.respawn());
        context.waitFor(c -> c.player != null && c.player.isAlive() && c.gui.screen() == null);
        context.waitTicks(20);
        say("back on their feet at " + along() + " of the road, the leader " + bossAway() + " blocks away");
        // Someone who does not stop for what the young man says runs into it all the same.
        walk("the leader again", 0, 1400, () -> boss() != null && (bossAway() < 8 || strikes()));
        say("the leader again at " + along() + " of the road");
        String goal = server.computeOnServer(s -> QuestModule.quests().objective(player(s)).orElseThrow().getString());
        say("the goal is " + goal);
        if (!goal.contains("다시")) throw new AssertionError("nothing asks to try again");
        faceBoss();
        picture("leader-again");
        // Whoever runs off is followed.
        until("the fight is on", 200, () -> server.computeOnServer(s -> boss(s).orElseThrow().fighting()));
        RpgWorldView.go(server, connection, road(along() + 50), 0, 0, 4);
        until("the leader follows", 1200, () -> bossAway() < 7);
        say("the leader has followed to " + along() + " of the road");
        expect(2);
        server.runOnServer(s -> boss(s).orElseThrow().hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(player(s)), 10000));
        context.waitTicks(12);
        picture("cracked");
        expect(3);
        if (!server.computeOnServer(s -> GearModule.smithing().state(player(s)).cracked())) throw new AssertionError("the sword is whole");
        until("he speaks of the crack", 400, () -> said().equals("say.rpgmod.young_man.crack.0"));
        face();
        picture("crack-said");
    }

    private static Optional<Boss> boss(MinecraftServer s) {
        return s.overworld().getEntitiesOfClass(Boss.class, player(s).getBoundingBox().inflate(96), LivingEntity::isAlive).stream().findFirst();
    }

    private Vec3 boss() {
        return server.computeOnServer(s -> boss(s).map(Boss::position).orElse(null));
    }

    private int bossAway() {
        return server.computeOnServer(s -> boss(s).map(boss -> Math.round(boss.distanceTo(player(s)))).orElse(999));
    }

    /** Whether it has begun to attack, which it does from some way off. */
    private boolean strikes() {
        return server.computeOnServer(s -> boss(s).filter(boss -> !boss.attackName().isEmpty()).isPresent());
    }

    private void faceBoss() {
        Vec3 boss = boss();
        if (boss != null) face(boss);
    }

    private static ServerPlayer player(MinecraftServer s) {
        return RpgWorldView.player(s);
    }

    private void say(String text) {
        System.out.println("RPG_ROADVIEW " + ticks / 20 + "s " + text);
    }

    private Vec3 man() {
        return server.computeOnServer(s -> NpcModule.scenes().figure(player(s)).map(Mannequin::position).orElse(null));
    }

    private int away() {
        return server.computeOnServer(s -> NpcModule.scenes().figure(player(s)).map(man -> Math.round(man.distanceTo(player(s)))).orElse(999));
    }

    private int along() {
        return server.computeOnServer(s -> new RpgWorld().along(s, ROAD, player(s).getX(), player(s).getZ(), 300).orElse(-1));
    }

    private int manAlong() {
        Vec3 man = man();
        return man == null ? -1 : server.computeOnServer(s -> new RpgWorld().along(s, ROAD, man.x, man.z, 300).orElse(-1));
    }

    private String said() {
        return server.computeOnServer(s -> NpcModule.townsfolk().words(player(s)).map(words -> ((TranslatableContents) words.getContents()).getKey()).orElse(""));
    }

    private int stage() {
        return server.computeOnServer(s -> QuestModule.quests().current(player(s)).filter(c -> c.quest().getPath().equals("first_road")).map(c -> c.index()).orElse(-1));
    }

    private void expect(int stage) {
        if (stage() != stage) throw new AssertionError("expected stage " + stage + ", got " + stage());
    }

    private static List<Goblin> goblins(MinecraftServer s) {
        return s.overworld().getEntitiesOfClass(Goblin.class, player(s).getBoundingBox().inflate(48), LivingEntity::isAlive);
    }

    private int goblins() {
        return server.computeOnServer(s -> goblins(s).size());
    }

    private double nearest() {
        return server.computeOnServer(s -> goblins(s).stream().mapToDouble(g -> g.distanceTo(player(s))).min().orElse(999));
    }

    private void kill(int count) {
        server.runOnServer(s -> goblins(s).stream().sorted(java.util.Comparator.comparingDouble(player(s)::distanceToSqr)).limit(count)
                .forEach(g -> g.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(player(s)), 1000)));
        server.runOnServer(s -> player(s).setHealth(player(s).getMaxHealth()));
    }

    /** Looks at the young man. */
    private void face() {
        Vec3 man = man();
        if (man != null) face(man);
    }

    private void face(Vec3 at) {
        context.runOnClient(c -> {
            Vec3 to = at.add(0, 1.6, 0).subtract(c.player.getEyePosition());
            c.player.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
            c.player.setXRot((float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
        });
        context.waitTicks(2);
    }

    /** Whether one stands on the ground there, and not up in a tree, to which there is no way: they grow at other spots every time. */
    private static boolean onTheGround(MinecraftServer s, BlockPos column) {
        s.overworld().getChunk(column.getX() >> 4, column.getZ() >> 4);
        BlockState top = s.overworld().getBlockState(s.overworld().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column).below());
        return top.getFluidState().isEmpty() && !top.is(BlockTags.LOGS) && !top.is(BlockTags.LEAVES);
    }

    /** The first spot of the road from there on where one stands on the ground. */
    private BlockPos road(int from) {
        return server.computeOnServer(s -> IntStream.range(0, 20).mapToObj(i -> new RpgWorld().column(s, ROAD, from + i, 0).orElseThrow())
                .filter(at -> onTheGround(s, at)).findFirst().orElseThrow());
    }

    private void picture(String what) {
        context.runOnClient(c -> c.gui.toastManager().clear());
        context.takeScreenshot("roadview-%02d-%s".formatted(shot++, what));
    }

    private void until(String what, int most, BooleanSupplier done) {
        for (int i = 0; i < most; i += 5) {
            if (done.getAsBoolean()) return;
            context.waitTicks(5);
            ticks += 5;
            hear();
        }
        throw new AssertionError(what + ": not within " + most / 20 + " seconds, he is " + away() + " away and at " + manAlong() + ", the player at " + along() + ", the leader " + bossAway() + " away, stage " + stage() + ", loaded around them " + loaded() + " of 49 chunks, on "
                + server.computeOnServer(s -> player(s).blockPosition().toShortString() + " " + s.overworld().getBlockState(player(s).blockPosition().below())));
    }

    /** Notes every line as it begins, and how he goes. */
    private void hear() {
        String said = said();
        if (!said.isEmpty() && !said.equals(heard)) say(said + ", he is " + away() + " away, " + goblins() + " goblins are there, the nearest " + Math.round(nearest()) + " away");
        if (!said.isEmpty()) heard = said;
        Vec3 man = man();
        if (man == null) return;
        var spot = server.computeOnServer(s -> RpgWorld.layout(s).orElseThrow().trails().stream().filter(trail -> trail.id().equals(ROAD)).findFirst().orElseThrow())
                .nearest(man.x, man.z, 50);
        // While he hides in the woods he may be farther off.
        astray = Math.max(astray, spot == null ? 99 : spot.distance());
    }

    private int potions() {
        return server.computeOnServer(s -> {
            int potions = 0;
            for (ItemStack stack : player(s).getInventory()) if (stack.is(Items.POTION)) potions += stack.getCount();
            return potions;
        });
    }

    /** Chunks where someone could turn up. */
    private int loaded() {
        return server.computeOnServer(s -> {
            BlockPos at = player(s).blockPosition();
            int loaded = 0;
            for (int x = -48; x <= 48; x += 16) {
                for (int z = -48; z <= 48; z += 16) if (s.overworld().isPositionEntityTicking(at.offset(x, 0, z))) loaded++;
            }
            return loaded;
        });
    }

    /** On foot along the road, like someone who follows it. */
    private void walk(String what, int side, int most, BooleanSupplier done) {
        context.getInput().holdKey(o -> o.keyUp);
        try {
            until(what, most, () -> {
                if (done.getAsBoolean()) return true;
                int ahead = along() + 7;
                Vec3 to = server.computeOnServer(s -> Vec3.atBottomCenterOf(new RpgWorld().column(s, ROAD, ahead, side).orElseThrow()));
                context.runOnClient(c -> {
                    c.player.setYRot((float) Math.toDegrees(Math.atan2(-(to.x - c.player.getX()), to.z - c.player.getZ())));
                    c.player.setXRot(4);
                });
                return false;
            });
        } finally {
            context.getInput().releaseKey(o -> o.keyUp);
        }
    }
}
