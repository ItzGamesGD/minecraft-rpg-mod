package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.client.gear.EnchantScreen;
import dev.itzgamesgd.rpgmod.client.npc.DialogueScreen;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.npc.Npcs;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;

/**
 * Decision 0090 in a real new 'RPG' world: the courier with the answer, the road with the young man, the mage on the third
 * floor and the enchant, and what is different afterwards. Opt-in with {@code -Drpgmod.taleview=true}, one of its parts with
 * {@code -Drpgmod.taleview.part=letter|road|wood|tower|after}. The parts {@code mine} and {@code retaken} are the story of the
 * sapphire mine and what is different after it (decision 0091).
 */
public final class TaleViewClientTest implements FabricClientGameTest {
    private static final String ROAD = "tower_road";
    /** What he says where, along the road. */
    private static final Map<Integer, String> SAID = Map.ofEntries(Map.entry(322, "edge.0"), Map.entry(466, "cart"), Map.entry(604, "stones"), Map.entry(730, "camp"),
            Map.entry(925, "graves.0"), Map.entry(1020, "wolf"), Map.entry(1235, "crystals"), Map.entry(1352, "lights"));
    private static final int UP = 18;
    private static final String MINE_ROAD = "mine_road";
    /** What the foreman says where, along the other road. */
    private static final Map<Integer, String> FOREMAN_SAID = Map.of(112, "road.wreck.0", 250, "road.camp", 294, "road.burnt");

    private ClientGameTestContext context;
    private TestDedicatedServerContext server;
    private TestDedicatedServerConnection connection;
    private StoryPlay play;
    private int shot;
    private String heard = "";

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.taleview")) {
            System.out.println("RPG_TALEVIEW_SKIPPED (set -Drpgmod.taleview=true to run)");
            return;
        }
        this.context = context;
        String part = System.getProperty("rpgmod.taleview.part", "");
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext started = RpgWorldView.create(context, "normal"); TestDedicatedServerConnection joined = started.connect()) {
            server = started;
            connection = joined;
            play = new StoryPlay(context, server, this::picture);
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            server.runOnServer(s -> ServerTickEvents.END_SERVER_TICK.register(this::follow));
            server.runOnServer(s -> {
                for (String command : new String[] {"time set 6000", "weather clear", "execute as @a run rpgmod class choose swordsman", "rpgmod level set @a 11",
                        "effect give @a minecraft:resistance infinite 4 true"}) RpgWorldView.command(s, command);
                QuestSkips.to(player(s), "undercroft_again.report");
                GearModule.smithing().set(player(s), new WeaponState(1, 0, false));
                player(s).setGameMode(GameType.SURVIVAL);
            });
            // The news of all that was skipped, one after the other.
            context.waitTicks(20 * 30);
            if (part.isEmpty() || part.equals("letter")) letter();
            if (part.isEmpty() || part.equals("road")) road(0, 800);
            if (part.isEmpty() || part.equals("road")) rest();
            if (part.isEmpty() || part.equals("wood")) wood();
            if (part.isEmpty() || part.equals("tower")) tower();
            if (part.isEmpty() || part.equals("after")) after();
            if (part.isEmpty() || part.equals("mine")) mine();
            if (part.isEmpty() || part.equals("mine") || part.equals("retaken")) retaken();
            System.out.println("RPG_TALEVIEW_COMPLETE");
        }
    }

    private void letter() {
        PlaceLookup.Anchor town = anchor("plains_town");
        RpgWorldView.go(server, connection, town.column(-23, 24), 0, town.yaw(90), 4);
        talk("guild_clerk", "clerk");
        play.close();
        reach("mage_tower.letter");
        RpgWorldView.go(server, connection, town.column(0, 26), 0, town.yaw(180), 4);
        play.listen("courier", "mage_tower.join", 20 * 90);
    }

    /** Along that part of the road, with a picture of him at everything he has a word for. */
    private void road(int from, int to) {
        if (from == 0) {
            skip("mage_tower.join");
            PlaceLookup.Anchor village = anchor("forest_village");
            RpgWorldView.go(server, connection, village.column(0, 30), 0, village.yaw(0), 4);
            play.listen("joins", "mage_tower.rest", 20 * 90);
        }
        safe(true);
        SAID.keySet().stream().sorted().filter(at -> at > from && at < to).forEach(at -> {
            // A little before it first: the ground takes its time, and he speaks as soon as he is there.
            along(ROAD, at - 34);
            until("he is there", 20 * 40, () -> near() && play.said().isEmpty());
            along(ROAD, at);
            String line = "say.rpgmod.young_man.road." + SAID.get(at);
            until("he says " + line, 20 * 60, () -> play.said().equals(line));
            context.waitTicks(10);
            picture("road-" + at);
            play.beside(4);
            picture("road-" + at + "-him");
        });
        safe(false);
    }

    private void along(String road, int at) {
        BlockPos here = column(road, at), on = column(road, at + 12);
        RpgWorldView.go(server, connection, here, 0, (float) Math.toDegrees(Math.atan2(here.getX() - on.getX(), on.getZ() - here.getZ())), 2);
    }

    private boolean near() {
        return server.computeOnServer(s -> NpcModule.scenes().figure(player(s)).filter(him -> him.distanceTo(player(s)) < 8).isPresent());
    }

    /** From the resting place to the tower. */
    private void wood() {
        skip("mage_tower.tower");
        road(800, 2000);
    }

    private void rest() {
        PlaceLookup.Anchor rest = anchor("forest_rest");
        RpgWorldView.go(server, connection, rest.column(-5, -10), 0, rest.yaw(0), 4);
        reach("mage_tower.fire");
        play.talkToHim("fire");
        play.close();
        reach("mage_tower.tower");
    }

    private void tower() {
        PlaceLookup.Anchor tower = anchor("mage_tower");
        safe(true);
        skip("mage_tower.tower");
        // Not there yet, and he comes along.
        RpgWorldView.go(server, connection, column(1440), 0, tower.yaw(0), 0);
        until("he has caught up", 20 * 60, this::near);
        // So far at a time that he is not left behind.
        for (int at = 1446; at <= 1560 && play.stage().equals("mage_tower.tower"); at += 6) {
            RpgWorldView.go(server, connection, column(at), 0, tower.yaw(0), 0);
            until("he keeps up", 20 * 40, () -> near() || play.stage().equals("mage_tower.mage"));
        }
        reach("mage_tower.mage");
        for (int i = 0; i < 60 && !play.said().endsWith("tower.first"); i++) context.waitTicks(1);
        play.beside(4);
        picture("runs-ahead");
        RpgWorldView.go(server, connection, tower.column(0, -30), 0, tower.yaw(0), 0);
        context.waitTicks(40);
        server.runOnServer(s -> climbs(s, tower));
        floor(tower, 5, -1, 90);
        until("he is up there", 20 * 40, this::near);
        context.waitTicks(20);
        picture("third-floor");
        floor(tower, 3, 0, 60);
        until("he has said so", 20 * 20, () -> play.said().endsWith("tower.there"));
        context.waitTicks(10);
        picture("he-is-here");
        floor(tower, -1, 1, 90);
        talk("tower_mage", "mage");
        play.close();
        reach("mage_tower.enchant");
        talk("tower_mage", "enchant");
        ScreenClicks.click(context, "인챈트 부탁하기");
        context.waitFor(c -> c.gui.screen() instanceof EnchantScreen, 200);
        picture("window");
        ScreenClicks.click(context, "무료로 걸기");
        play.close();
        reach("mage_tower.letters");
        play.hear("letters");
        play.close();
        reach("mage_tower.after");
        floor(tower, 1, 1, 0);
        play.hear("after");
        play.close();
        until("all is told", 100, () -> play.stage().isEmpty());
        picture("end");
        // Whoever goes there by the menu is on that floor too, and not on the roof.
        server.runOnServer(s -> QuestModule.quests().menu().go(player(s), "mage_tower", 7));
        context.waitTicks(60);
        picture("by-the-menu");
        double high = server.computeOnServer(s -> player(s).getY() - ground(s, tower));
        if (Math.abs(high - UP) > 1) throw new AssertionError("the menu puts them " + high + " above the ground");
        safe(false);
    }

    /** What is different once it is over. */
    private void after() {
        server.runOnServer(s -> QuestSkips.over(player(s)));
        PlaceLookup.Anchor tower = anchor("mage_tower"), town = anchor("plains_town");
        RpgWorldView.go(server, connection, tower.column(0, -30), 0, tower.yaw(0), 0);
        floor(tower, -1, 1, 90);
        talk("tower_mage", "mage-after");
        picture("mage-after");
        play.close();
        // It has been put there while nobody looked.
        RpgWorldView.go(server, connection, tower.column(9, -20), 0, tower.yaw(31), 12);
        context.waitTicks(80);
        picture("stones-sent");
        RpgWorldView.go(server, connection, town.column(-22, 23), 0, town.yaw(0), 10);
        context.waitTicks(60);
        picture("notice");
        RpgWorldView.go(server, connection, town.column(-23, 24), 0, town.yaw(90), 4);
        talk("guild_clerk", "clerk-after");
        play.close();
    }

    // ---- the sapphire mine

    private void mine() {
        PlaceLookup.Anchor town = anchor("plains_town"), mine = anchor("plains_mine");
        skip("sapphire_mine.clerk");
        RpgWorldView.go(server, connection, town.column(-23, 24), 0, town.yaw(90), 4);
        talk("guild_clerk", "mine-clerk");
        play.close();
        reach("sapphire_mine.foreman");
        RpgWorldView.go(server, connection, town.column(215, 0), 0, town.yaw(-90), 0);
        play.look("foreman-waits", 4);
        play.talkToHim("foreman");
        play.close();
        reach("sapphire_mine.road");
        safe(true);
        FOREMAN_SAID.keySet().stream().sorted().forEach(at -> {
            along(MINE_ROAD, at - 34);
            until("she is there", 20 * 40, () -> near() && play.said().isEmpty());
            along(MINE_ROAD, at);
            String line = "say.rpgmod.foreman." + FOREMAN_SAID.get(at);
            until("she says " + line, 20 * 60, () -> play.said().equals(line));
            context.waitTicks(10);
            picture("mine-road-" + at);
            play.beside(4);
            picture("mine-road-" + at + "-her");
        });
        RpgWorldView.go(server, connection, mine.column(0, 60), 0, mine.yaw(180), 4);
        reach("sapphire_mine.centurion");
        until("she explains it", 20 * 40, () -> play.said().endsWith("mine.first"));
        play.beside(4);
        picture("mine-first");
        // Down to where he stands, who is there again as soon as there is no more peace.
        safe(false);
        pit(0, -24, 180);
        until("he is there", 20 * 60, () -> server.computeOnServer(s -> centurion(s).isPresent()));
        until("she has come down", 20 * 40, this::near);
        context.waitTicks(40);
        picture("mine-centurion");
        server.runOnServer(s -> centurion(s).orElseThrow().hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(player(s)), 10000));
        reach("sapphire_mine.boxes");
        safe(true);
        until("she sees the boxes", 20 * 60, () -> play.said().endsWith("foreman.pit"));
        play.beside(4);
        picture("mine-pit");
        pit(5, -45, 200);
        context.waitTicks(40);
        picture("mine-boxes");
        for (int i = 0; i < 10 && play.stage().equals("sapphire_mine.boxes"); i++) {
            double[] at = server.computeOnServer(s -> {
                BlockPos column = NpcModule.sights().where(player(s), "mine_boxes").orElseThrow();
                return new double[] {column.getX() + 0.5, column.getZ() + 0.5};
            });
            context.runOnClient(c -> {
                c.player.setYRot((float) Math.toDegrees(Math.atan2(c.player.getX() - at[0], at[1] - c.player.getZ())));
                c.player.setXRot(24);
            });
            context.waitTicks(2);
            context.getInput().pressKey(options -> options.keyUse);
            context.waitTicks(20);
        }
        picture("mine-boxes-found");
        reach("sapphire_mine.truth");
        play.hear("truth");
        play.close();
        reach("sapphire_mine.report");
        RpgWorldView.go(server, connection, mine.column(8, 55), 0, mine.yaw(-90), 4);
        until("she is back at the entrance", 20 * 60, this::near);
        play.look("mine-foreman-stays", 4);
        BlockPos banker = server.computeOnServer(s -> NpcModule.npcs().column(s, "royal_banker").orElseThrow());
        RpgWorldView.go(server, connection, banker.offset(2, 0, 2), 0, 0, 4);
        talk("royal_banker", "mine-report");
        play.close();
        until("all is told", 100, () -> play.stage().isEmpty());
        picture("mine-end");
        safe(false);
    }

    /** What is different once the mine is taken back. */
    private void retaken() {
        server.runOnServer(s -> QuestSkips.over(player(s)));
        safe(true);
        PlaceLookup.Anchor town = anchor("plains_town"), mine = anchor("plains_mine");
        // What was skipped to get here is still being announced.
        context.getInput().pressKey(options -> options.keyToggleGui);
        RpgWorldView.go(server, connection, mine.column(1, 59), 0, mine.yaw(180), 0);
        context.waitTicks(80);
        picture("retaken-entrance");
        RpgWorldView.go(server, connection, mine.column(4, 56), 0, mine.yaw(-140), 6);
        context.waitTicks(60);
        picture("retaken-miners");
        RpgWorldView.go(server, connection, mine.column(-1, 57), 0, mine.yaw(80), 14);
        context.waitTicks(40);
        picture("retaken-cart");
        RpgWorldView.go(server, connection, town.column(214, 0), 0, town.yaw(-35), 8);
        context.waitTicks(60);
        picture("farm-family");
        // From here on with what the windows show.
        context.getInput().pressKey(options -> options.keyToggleGui);
        RpgWorldView.go(server, connection, town.column(-23, 24), 0, town.yaw(90), 4);
        talk("guild_clerk", "clerk-retaken");
        ScreenClicks.click(context, "의뢰를 볼게요");
        context.waitTicks(20);
        picture("board");
        play.close();
        safe(false);
    }

    private void pit(int x, int z, float yaw) {
        PlaceLookup.Anchor mine = anchor("plains_mine");
        RpgWorldView.go(server, connection, mine.column(x, z), 0, mine.yaw(yaw), 8);
    }

    private static Optional<Goblin> centurion(MinecraftServer s) {
        return s.overworld().getEntitiesOfClass(Goblin.class, player(s).getBoundingBox().inflate(48), orc -> orc.kind() == Goblin.Kind.ORC_CENTURION && orc.isAlive()).stream().findFirst();
    }

    /** Whether somebody can walk all the way up from the yard. */
    private static void climbs(MinecraftServer s, PlaceLookup.Anchor tower) {
        int ground = ground(s, tower);
        BlockPos from = tower.column(0, -20).atY(ground), to = tower.column(0, 3).atY(ground + UP);
        WanderingTrader scout = (WanderingTrader) EntityTypes.WANDERING_TRADER.create(s.overworld(), EntitySpawnReason.EVENT);
        scout.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(128);
        scout.snapTo(from.getX() + 0.5, from.getY(), from.getZ() + 0.5, 0, 0);
        scout.setOnGround(true);
        scout.getNavigation().setMaxVisitedNodesMultiplier(20);
        Path path = scout.getNavigation().createPath(to, 1);
        System.out.println("RPG_TALEVIEW the way up is " + (path == null ? "nowhere" : path.getNodeCount() + " blocks long and " + (path.canReach() ? "whole" : "ends at " + path.getEndNode().asBlockPos().subtract(from))));
    }

    // ---- helpers

    /** Writes down whatever is said over a head, for what no picture has caught. */
    private void follow(MinecraftServer s) {
        if (s.getPlayerList().getPlayers().isEmpty()) return;
        String now = NpcModule.townsfolk().words(player(s)).map(words -> words.getContents() instanceof TranslatableContents says ? says.getKey() : words.getString()).orElse("");
        Optional<Mannequin> him = NpcModule.scenes().figure(player(s));
        String state = QuestModule.quests().current(player(s)).map(at -> at.stage().text()).orElse("") + (him.isPresent() ? ", he is there, says: " : ", he is not there, said: ") + now;
        if (state.equals(heard)) return;
        heard = state;
        System.out.println("RPG_TALEVIEW " + s.getTickCount() + " " + state + him.map(who -> " " + who.position() + ", " + who.distanceTo(player(s)) + " away").orElse("") + ", the player at " + player(s).position());
    }

    private static int ground(MinecraftServer s, PlaceLookup.Anchor tower) {
        BlockPos open = tower.column(0, -20);
        s.overworld().getChunk(open.getX() >> 4, open.getZ() >> 4);
        return s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, open.getX(), open.getZ());
    }

    /** On the third floor, at that column of the plan. */
    private void floor(PlaceLookup.Anchor tower, int x, int z, float yaw) {
        server.runOnServer(s -> {
            BlockPos at = tower.column(x, z).atY(ground(s, tower) + UP);
            player(s).teleportTo(s.overworld(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), tower.yaw(yaw), 8, true);
        });
        connection.waitForClientboundPackets();
        context.waitTicks(20);
    }

    /** Nothing happens to the player, and nobody is about who would want it. */
    private void safe(boolean safe) {
        server.runOnServer(s -> {
            player(s).getAbilities().invulnerable = safe;
            RpgWorldView.command(s, "difficulty " + (safe ? "peaceful" : "normal"));
        });
    }

    private void skip(String stage) {
        server.runOnServer(s -> QuestSkips.to(player(s), stage));
    }

    private void reach(String stage) {
        until(stage + " is next", 20 * 20, () -> play.stage().equals(stage));
    }

    private BlockPos column(int at) {
        return column(ROAD, at);
    }

    private BlockPos column(String road, int at) {
        return server.computeOnServer(s -> new RpgWorld().column(s, road, at, 0).orElseThrow());
    }

    private PlaceLookup.Anchor anchor(String place) {
        return server.computeOnServer(s -> new RpgWorld().anchor(s, place).orElseThrow());
    }

    /** Up to them, and to the last page of what they say. */
    private void talk(String npc, String name) {
        until(npc + " is there", 20 * 120, () -> server.computeOnServer(s -> person(s, npc).isPresent()));
        for (int i = 0; i < 10 && context.computeOnClient(c -> c.gui.screen() == null); i++) {
            double[] at = server.computeOnServer(s -> person(s, npc).map(who -> new double[] {who.getX(), who.getZ()}).orElseThrow());
            context.runOnClient(c -> {
                c.player.setYRot((float) Math.toDegrees(Math.atan2(c.player.getX() - at[0], at[1] - c.player.getZ())));
                c.player.setXRot(12);
            });
            context.waitTicks(1);
            context.getInput().pressKey(options -> options.keyUse);
            context.waitTicks(20);
        }
        if (!context.computeOnClient(c -> c.gui.screen() instanceof DialogueScreen)) {
            picture("no-talk");
            throw new AssertionError(npc + " does not talk, at " + play.stage());
        }
        play.hear(name);
    }

    private static Optional<Mannequin> person(MinecraftServer s, String npc) {
        return player(s).level().getEntitiesOfClass(Mannequin.class, player(s).getBoundingBox().inflate(6), one -> Npcs.idOf(one).filter(npc::equals).isPresent()).stream()
                .min((a, b) -> Double.compare(a.distanceToSqr((Entity) player(s)), b.distanceToSqr((Entity) player(s))));
    }

    private static ServerPlayer player(MinecraftServer s) {
        return RpgWorldView.player(s);
    }

    private void picture(String what) {
        context.runOnClient(c -> c.gui.toastManager().clear());
        context.takeScreenshot("taleview-%02d-%s".formatted(shot++, what));
    }

    private void until(String what, int most, BooleanSupplier done) {
        for (int i = 0; i < most; i += 2) {
            if (done.getAsBoolean()) return;
            if (i % 200 == 100) {
                System.out.println("RPG_TALEVIEW waits until " + what + ": the player is at " + server.computeOnServer(s -> player(s).position()
                        + ", the young man " + NpcModule.scenes().figure(player(s)).map(him -> him.position().toString()).orElse("nowhere")));
            }
            context.waitTicks(2);
        }
        picture("never");
        throw new AssertionError(what + ": not within " + most / 20 + " seconds, at " + play.stage() + ", last said " + play.said());
    }
}
