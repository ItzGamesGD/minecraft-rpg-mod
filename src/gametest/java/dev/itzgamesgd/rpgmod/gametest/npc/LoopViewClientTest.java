package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.combat.status.StatusScreen;
import dev.itzgamesgd.rpgmod.client.gear.RuneScreen;
import dev.itzgamesgd.rpgmod.client.gear.SmithingScreen;
import dev.itzgamesgd.rpgmod.client.npc.DialogueScreen;
import dev.itzgamesgd.rpgmod.client.quest.ObjectiveHud;
import dev.itzgamesgd.rpgmod.client.quest.RequestScreen;
import dev.itzgamesgd.rpgmod.client.waypoint.WaypointScreen;
import dev.itzgamesgd.rpgmod.client.zone.DungeonScreen;
import dev.itzgamesgd.rpgmod.combat.boss.BossSites;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.status.Status;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingTrack;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.waypoint.WaypointModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import dev.itzgamesgd.rpgmod.zone.ZoneModule;
import dev.itzgamesgd.rpgmod.zone.dungeon.DungeonRun;
import dev.itzgamesgd.rpgmod.zone.dungeon.Dungeons;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.level.GameType;

/**
 * The whole loop of decision 0044 in one go, in the order its quests lead: the smith, the guild and its first request,
 * the hunting ground, +3, the bandit chief, the dungeon, +10, the breakthrough and a merged rune. Every talk, window and
 * button is pressed as a player does. The enemies fall at once and what the smith asks for is handed out: how long that
 * takes is measured elsewhere (HuntMeasure). The first quest has a test of its own (QuestViewClientTest).
 * Opt-in with {@code -Drpgmod.loopview=true}.
 */
public final class LoopViewClientTest implements FabricClientGameTest {
    private static final int[][] CLEARINGS = {{-18, 27}, {20, 19}, {33, -6}, {7, -4}, {1, -31}, {-27, -5}};

    private ClientGameTestContext context;
    private TestDedicatedServerContext server;
    private TestDedicatedServerConnection connection;
    private PlaceLookup.Anchor town;
    private PlaceLookup.Anchor ground;
    private int picture;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.loopview")) {
            System.out.println("RPG_LOOPVIEW_SKIPPED (set -Drpgmod.loopview=true to run)");
            return;
        }
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext started = RpgWorldView.create(context, "normal");
             TestDedicatedServerConnection joined = started.connect()) {
            this.context = context;
            server = started;
            connection = joined;
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            server.runOnServer(s -> {
                for (String command : new String[] {"time set 6000", "weather clear", "execute as @a run rpgmod class choose swordsman",
                        "effect give @a minecraft:resistance infinite 4 true"}) RpgWorldView.command(s, command);
                QuestSkips.to(RpgWorldView.player(s), "first_road", 9);
                RpgWorldView.player(s).setGameMode(GameType.SURVIVAL);
            });
            town = anchor("plains_town");
            ground = anchor("forest_hunting");
            kingdom();
            firstRequest();
            chief();
            dungeon();
            breakthrough();
            rune();
            System.out.println("RPG_LOOPVIEW_COMPLETE");
        }
    }

    private void kingdom() {
        // Where whoever lost to the bandit chief wakes up. The fight is AmbushViewClientTest's.
        talk(town, 4, 93, 180);
        next(3);
        shot("guard-found-them");
        asks("guild_start.smith");
        go(town, 0, 24, 180);
        until(s -> WaypointModule.waypoints().found(RpgWorldView.player(s)).contains("kingdom"), "the waypoint of the kingdom was not found");
        // What the first quest paid is enough for the first step.
        smith("수리 후 +1 강화");
        weapon(0, 1);
        asks("guild_start.guild");
    }

    private void firstRequest() {
        talk(town, -23, 24, 90);
        shot("clerk");
        next(1);
        asks("guild_start.request");
        ScreenClicks.click(context, "의뢰를 볼게요");
        window(RequestScreen.class);
        shot("board");
        ScreenClicks.click(context, "받기");
        context.waitFor(c -> c.gui.screen() == null);
        context.waitFor(c -> ObjectiveHud.INSTANCE.shown().filter(view -> view.request()).isPresent());
        String taken = context.computeOnClient(c -> ObjectiveHud.INSTANCE.shown().orElseThrow().text().getString());
        System.out.println("RPG_LOOPVIEW took " + taken);
        go(ground, 0, 46, 180);
        context.waitTicks(40);
        shot("hunting-ground");
        int laps = 0;
        while (!server.computeOnServer(s -> QuestModule.quests().requests().ready(RpgWorldView.player(s))) && laps < 2) {
            for (int[] at : CLEARINGS) {
                go(ground, at[0], at[1] + 9, 180);
                // Whoever is put down beside a pack's place sees it come after three seconds.
                for (int i = 0; i < 12 && server.computeOnServer(s -> goblins(RpgWorldView.player(s)).isEmpty()); i++) context.waitTicks(10);
                kill();
            }
            laps++;
        }
        boolean ready = server.computeOnServer(s -> QuestModule.quests().requests().ready(RpgWorldView.player(s)));
        System.out.println("RPG_LOOPVIEW after " + laps + " laps the request is " + (ready ? "done" : "not done: finished by command"));
        if (!ready) run("rpgmod request finish @a");
        // Back the way a player goes: the waypoint.
        go(ground, 5, 40, -90);
        shot("waypoint");
        until(s -> !Status.current().vitals().fighting(RpgWorldView.player(s)), "the fight never ended, and nobody travels out of one");
        use(WaypointScreen.class);
        ScreenClicks.click(context, "왕국");
        BlockPos square = town.column(0, 18);
        context.waitFor(c -> Math.hypot(c.player.getX() - square.getX(), c.player.getZ() - square.getZ()) < 3, RpgWorldView.CHUNK_TIMEOUT);
        talk(town, -23, 24, 90);
        ScreenClicks.click(context, "의뢰를 볼게요");
        window(RequestScreen.class);
        ScreenClicks.click(context, "보고");
        context.waitTicks(20);
        shot("paid");
        asks("guild_start.stronger");
        smith("+2 강화", "+3 강화");
        weapon(0, 3);
        asks("bandit_chief.ask");
    }

    private void chief() {
        talk(town, 4, 93, 180);
        shot("guard");
        asks("bandit_chief.go");
        PlaceLookup.Anchor clearing = anchor("forest_clearing");
        go(clearing, -28, 1, -90);
        go(clearing, -10, 0, -90);
        until(s -> BossSites.out() != null && BossSites.out().fighting(), "he never began to fight");
        shot("chief");
        run("damage @e[type=rpgmod:bandit_chief,limit=1] 100000 minecraft:player_attack by @a[limit=1]");
        asks("bandit_chief.report");
        talk(town, 4, 93, 180);
        shot("guard-pays");
        asks("undercroft.ask");
    }

    private void dungeon() {
        talk(town, -23, 24, 90);
        asks("undercroft.clear");
        go(ground, 14, 39, -90);
        use(DungeonScreen.class);
        shot("dungeon-gate");
        ScreenClicks.click(context, "들어가기");
        context.waitFor(c -> c.gui.screen() == null && c.level.dimension() == Dungeons.DIMENSION, RpgWorldView.CHUNK_TIMEOUT);
        for (int room = 1; room <= 2; room++) {
            int in = room;
            server.runOnServer(s -> {
                ServerPlayer player = RpgWorldView.player(s);
                BlockPos at = run(s).middle(in).south(10);
                player.teleportTo(player.level(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), 180, 0, true);
            });
            for (int wave = 0; wave < 2; wave++) {
                until(s -> !run(s).mobs().isEmpty(), "nobody came out in room " + room);
                context.waitTicks(10);
                server.runOnServer(s -> run(s).slay(RpgWorldView.player(s).level()));
                context.waitTicks(4);
            }
        }
        until(s -> run(s).won(), "the dungeon is not cleared");
        context.waitTicks(20);
        shot("dungeon-cleared");
        run("rpgmod dungeon leave @a");
        context.waitFor(c -> c.level.dimension() != Dungeons.DIMENSION, RpgWorldView.CHUNK_TIMEOUT);
        asks("undercroft.report");
        talk(town, -23, 24, 90);
        asks("breakthrough.highest");
    }

    private void breakthrough() {
        smith("+4 강화", "+5 강화", "+6 강화", "+7 강화", "+8 강화", "+9 강화", "+10 강화");
        weapon(0, 10);
        asks("breakthrough.through");
        smith("돌파");
        weapon(1, 0);
        until(s -> QuestModule.quests().objective(RpgWorldView.player(s)).isEmpty(), "that was the last quest, but there is another objective");
    }

    /** The chief's quest and the last one paid the same rune: two of them merge, now that the weapon can bear it. */
    private void rune() {
        // And one that hunting may bring as well: the window has to turn to the merged one although some are left.
        run("rpgmod rune give @a fire_1");
        context.getInput().pressKey(InputConstants.KEY_K);
        window(StatusScreen.class);
        shot("status");
        ScreenClicks.click(context, "룬");
        window(RuneScreen.class);
        shot("runes");
        ScreenClicks.click(context, "합성");
        context.waitTicks(5);
        ScreenClicks.click(context, "한 번 더");
        context.waitTicks(10);
        shot("merged");
        run("rpgmod skills reset @a");
        ScreenClicks.click(context, "장착");
        context.waitTicks(10);
        context.setScreen(() -> null);
        go(ground, 7, 5, 180);
        context.waitTicks(40);
        shot("fire-2");
        String look = server.computeOnServer(s -> String.valueOf(RpgWorldView.player(s).getInventory().getItem(0).get(DataComponents.ITEM_MODEL)));
        if (!look.equals("rpgmod:swordsman_sword_fire_2")) throw new AssertionError("the sword should look like the merged rune, is " + look);
    }

    // ---- as a player does

    /** Up to the smith, his talk, his window, and these buttons one after the other with what each of them costs. */
    private void smith(String... buttons) {
        // Before the window opens, as a player comes with what they found. The very first step is paid by the first quest.
        if (!buttons[0].endsWith("+1 강화")) server.runOnServer(s -> supply(RpgWorldView.player(s), buttons.length));
        talk(town, -47, -6, 90);
        if (buttons[0].endsWith("+1 강화")) next(2);
        ScreenClicks.click(context, "검을 강화할게요");
        window(SmithingScreen.class);
        for (String button : buttons) {
            WeaponState before = weapon();
            ScreenClicks.click(context, button);
            until(s -> !GearModule.smithing().state(RpgWorldView.player(s)).equals(before), button + " did nothing, the weapon is still " + before);
            // For the window to show it.
            context.waitTicks(10);
        }
        shot("smith" + buttons[buttons.length - 1].replaceAll("[^0-9]", ""));
        context.setScreen(() -> null);
        context.waitTicks(5);
    }

    /** What the next steps of the weapon cost. */
    private static void supply(ServerPlayer player, int steps) {
        SmithingTrack track = GearModule.smithing().trackOf(player).orElseThrow();
        WeaponState now = GearModule.smithing().state(player);
        SmithingTrack.Tier tier = track.tier(now);
        for (int i = 0; i < steps; i++) {
            SmithingTrack.Cost cost = now.level() + i < tier.maxLevel() ? tier.next(now.level() + i).cost() : tier.breakthrough().orElseThrow().cost();
            cost.money().forEach((id, count) -> PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), p -> p.addMoney(id, count)));
            cost.materials().forEach((id, count) -> player.getInventory().placeItemBackInInventory(Materials.stack(id, count), Prediction.SERVER_ONLY));
        }
    }

    private void talk(PlaceLookup.Anchor place, int dx, int dz, float yaw) {
        go(place, dx, dz, yaw);
        context.waitTicks(80);
        use(DialogueScreen.class);
        context.waitTicks(60);
    }

    /** Hears so many more pages. */
    private void next(int pages) {
        for (int i = 0; i < pages; i++) {
            ScreenClicks.click(context, "다음");
            context.waitTicks(60);
        }
    }

    private void use(Class<?> opens) {
        context.waitTicks(10);
        context.getInput().pressKey(options -> options.keyUse);
        window(opens);
    }

    private void window(Class<?> screen) {
        context.waitFor(c -> screen.isInstance(c.gui.screen()));
        context.waitTicks(5);
    }

    private void go(PlaceLookup.Anchor place, int dx, int dz, float yaw) {
        context.setScreen(() -> null);
        RpgWorldView.go(server, connection, place.column(dx, dz), 0, place.yaw(yaw), 2);
        context.waitTicks(20);
    }

    private void kill() {
        server.runOnServer(s -> {
            ServerPlayer player = RpgWorldView.player(s);
            for (Goblin goblin : goblins(player)) {
                goblin.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(player), 1000);
            }
        });
        context.waitTicks(5);
    }

    private static List<Goblin> goblins(ServerPlayer player) {
        return player.level().getEntitiesOfClass(Goblin.class, player.getBoundingBox().inflate(18), Goblin::isAlive);
    }

    private void run(String command) {
        server.runOnServer(s -> RpgWorldView.command(s, command));
    }

    private void shot(String name) {
        context.runOnClient(c -> c.gui.toastManager().clear());
        context.takeScreenshot("loopview-" + String.format("%02d", ++picture) + "-" + name);
    }

    // ---- what should be so

    private PlaceLookup.Anchor anchor(String place) {
        return server.computeOnServer(s -> new RpgWorld().anchor(s, place).orElseThrow());
    }

    private static DungeonRun run(MinecraftServer s) {
        return ZoneModule.dungeons().run(RpgWorldView.player(s)).orElseThrow();
    }

    /** The objective on the screen is this stage of this quest. */
    private void asks(String stage) {
        until(s -> QuestModule.quests().objective(RpgWorldView.player(s)).map(Object::toString).orElse("").contains("quest.rpgmod." + stage),
                "the objective should be " + stage + ", is " + server.computeOnServer(s -> QuestModule.quests().objective(RpgWorldView.player(s)).toString()));
    }

    private WeaponState weapon() {
        return server.computeOnServer(s -> GearModule.smithing().state(RpgWorldView.player(s)));
    }

    private void weapon(int tier, int level) {
        WeaponState now = weapon();
        if (!now.equals(new WeaponState(tier, level, false))) throw new AssertionError("the weapon should be tier " + tier + " +" + level + ", is " + now);
    }

    private void until(Predicate<MinecraftServer> met, String otherwise) {
        for (int i = 0; i < 300; i++) {
            if (server.computeOnServer(met::test)) return;
            context.waitTick();
        }
        throw new AssertionError(otherwise);
    }
}
