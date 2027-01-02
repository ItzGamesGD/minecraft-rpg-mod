package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.client.npc.DialogueScreen;
import dev.itzgamesgd.rpgmod.combat.boss.Ambushes;
import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/**
 * Decision 0067 in a real new 'RPG' world: the bandit chief stops the player on the way to the kingdom, keeps up with
 * them when they run, comes again when they were gone, wins against real blows, and the guard and the smith say why and
 * what to do. Opt-in with {@code -Drpgmod.ambushview=true}.
 */
public final class AmbushViewClientTest implements FabricClientGameTest {
    private static final String ROAD = "forest_road";

    private ClientGameTestContext context;
    private TestDedicatedServerContext server;
    private TestDedicatedServerConnection connection;
    private int shot = 1;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.ambushview")) {
            System.out.println("RPG_AMBUSHVIEW_SKIPPED (set -Drpgmod.ambushview=true to run)");
            return;
        }
        this.context = context;
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext started = RpgWorldView.create(context, "normal")) {
            server = started;
            try (TestDedicatedServerConnection joined = started.connect()) {
                connection = joined;
                context.waitFor(c -> c.player != null && c.level != null);
                context.runOnClient(c -> c.options.renderDistance().set(8));
                server.runOnServer(s -> {
                    for (String command : new String[] {"time set 6000", "weather clear", "execute as @a run rpgmod class choose swordsman"}) RpgWorldView.command(s, command);
                    QuestSkips.to(player(s), "first_road", 6);
                    player(s).setGameMode(GameType.SURVIVAL);
                });
                road(620, 0);
                context.waitTicks(40);
                if (phase().isPresent()) {
                    throw new AssertionError("they come too early, at " + server.computeOnServer(s -> new RpgWorld().along(s, ROAD, player(s).getX(), player(s).getZ(), 60) + " of the road, "
                            + new RpgWorld().anchor(s, "plains_town").map(town -> Math.hypot(player(s).getX() - town.x(), player(s).getZ() - town.z())).orElseThrow() + " from the middle of the kingdom"));
                }
                road(655, 0);
                until("someone stops the player", 60, () -> phase().isPresent());
                context.waitTicks(25);
                picture("stops");
                run();
            }
            try (TestDedicatedServerConnection joined = started.connect()) {
                connection = joined;
                context.waitFor(c -> c.player != null && c.level != null);
                if (stage() != 6) throw new AssertionError("whoever left has not lost the letter, at " + stage());
                server.runOnServer(s -> player(s).setHealth(player(s).getMaxHealth()));
                road(655, 0);
                until("they are there again", 60, () -> phase().isPresent());
                fight();
                guard();
                smith();
                System.out.println("RPG_AMBUSHVIEW_COMPLETE");
            }
        }
    }

    /** Away from him as fast as one can. */
    private void run() {
        until("he begins", 120, () -> boss(boss -> boss.fighting() && !boss.entering()));
        BlockPos back = server.computeOnServer(s -> new RpgWorld().column(s, ROAD, 600, 0).orElseThrow());
        double farthest = 0;
        // Over the steps of the road, as anyone would.
        context.runOnClient(c -> c.options.autoJump().set(true));
        for (int i = 0; i < 24; i++) {
            context.runOnClient(c -> {
                c.player.setYRot((float) Math.toDegrees(Math.atan2(-(back.getX() - c.player.getX()), back.getZ() - c.player.getZ())));
                c.options.keyUp.setDown(true);
                c.options.keySprint.setDown(true);
            });
            context.waitTicks(5);
            farthest = Math.max(farthest, server.computeOnServer(s -> Ambushes.ambushes().before(player(s)).map(boss -> (double) boss.distanceTo(player(s))).orElse(0.0)));
        }
        context.runOnClient(c -> {
            c.options.keyUp.setDown(false);
            c.options.keySprint.setDown(false);
            c.options.autoJump().set(false);
        });
        say("whoever runs has him " + Math.round(farthest) + " blocks behind them at most, " + phase());
        // While he throws his axes he stands, but nobody gets rid of him.
        until("he has caught up", 160, () -> server.computeOnServer(s -> Ambushes.ambushes().before(player(s)).filter(boss -> boss.distanceTo(player(s)) < 8).isPresent()));
        face();
        picture("runs-after");
    }

    private void fight() {
        ItemsBefore before = items();
        if (!letter()) throw new AssertionError("there is no letter to take");
        until("he begins", 120, () -> boss(boss -> boss.fighting() && !boss.entering()));
        int began = tick();
        context.runOnClient(c -> c.player.setYRot(c.player.getYRot() + 180));
        context.waitTicks(3);
        picture("the-way-back");
        while (phase().equals(Optional.of("FIGHT"))) {
            face();
            context.getInput().pressKey(options -> options.keyAttack);
            context.waitTicks(10);
            if (tick() - began == 60 || tick() - began == 63) picture("fight");
        }
        say("the fight took " + (tick() - began) / 20 + " seconds, he has " + server.computeOnServer(s -> Ambushes.ambushes().before(player(s)).map(b -> b.getHealth() + "/" + b.getMaxHealth()).orElse("gone"))
                + ", the player " + server.computeOnServer(s -> player(s).getHealth()));
        until("the last blow", 200, () -> phase().equals(Optional.of("BLOW")));
        face();
        context.waitTicks(14);
        picture("last-blow");
        until("it falls", 40, () -> phase().equals(Optional.of("WORDS")));
        context.waitTicks(6);
        picture("sword-flies");
        context.waitTicks(40);
        face();
        picture("words-1");
        context.waitTicks(75);
        picture("words-2");
        until("it gets dark", 200, () -> phase().equals(Optional.of("DARK")));
        context.waitTicks(26);
        picture("darkens");
        until("they wake", 200, () -> stage() == 7);
        context.waitTicks(10);
        picture("dark");
        PlaceLookup.Anchor town = server.computeOnServer(s -> new RpgWorld().anchor(s, "plains_town").orElseThrow());
        BlockPos spot = town.column(3, 217);
        if (server.computeOnServer(s -> Math.hypot(player(s).getX() - spot.getX() - 0.5, player(s).getZ() - spot.getZ() - 0.5)) > 2) throw new AssertionError("they wake somewhere else");
        if (letter()) throw new AssertionError("they still have the letter");
        if (!items().equals(before)) throw new AssertionError("something is lost: " + before + ", now " + items());
    }

    private void guard() {
        // Nobody clicked on him.
        context.waitFor(c -> c.gui.screen() instanceof DialogueScreen, 400);
        for (int page = 1; page <= 6; page++) {
            context.waitTicks(60);
            picture("guard-" + page);
            if (page < 6) ScreenClicks.click(context, "다음");
        }
        context.setScreen(() -> null);
        context.waitTicks(25);
        picture("at-the-gate");
        asks("guild_start.smith");
    }

    private void smith() {
        PlaceLookup.Anchor town = server.computeOnServer(s -> new RpgWorld().anchor(s, "plains_town").orElseThrow());
        RpgWorldView.go(server, connection, town.column(-47, -6), 0, town.yaw(90), 2);
        context.waitTicks(80);
        context.getInput().pressKey(options -> options.keyUse);
        context.waitFor(c -> c.gui.screen() instanceof DialogueScreen);
        for (int page = 1; page <= 3; page++) {
            context.waitTicks(60);
            picture("smith-" + page);
            if (page < 3) ScreenClicks.click(context, "다음");
        }
        ScreenClicks.click(context, "검을 강화할게요");
        context.waitTicks(20);
        picture("smithing");
        ScreenClicks.click(context, "수리 후 +1 강화");
        until("the crack is gone", 60, () -> server.computeOnServer(s -> GearModule.smithing().state(player(s)).equals(new WeaponState(1, false))));
        context.waitTicks(10);
        picture("mended");
        context.setScreen(() -> null);
        until("the quest goes on", 60, () -> server.computeOnServer(s -> QuestModule.quests().current(player(s)).orElseThrow().index()) == 1);
    }

    private record ItemsBefore(String weapon, int scrap) {
    }

    private ItemsBefore items() {
        return server.computeOnServer(s -> new ItemsBefore(player(s).getInventory().getItem(0).toString(), Materials.count(player(s), "iron_scrap")));
    }

    private boolean letter() {
        return server.computeOnServer(s -> player(s).getInventory().getNonEquipmentItems().stream().anyMatch(stack -> ItemMarks.keepsake(stack).isPresent()));
    }

    private static ServerPlayer player(MinecraftServer s) {
        return RpgWorldView.player(s);
    }

    private void road(int at, int side) {
        BlockPos column = server.computeOnServer(s -> new RpgWorld().column(s, ROAD, at, side).orElseThrow());
        BlockPos on = server.computeOnServer(s -> new RpgWorld().column(s, ROAD, at + 12, 0).orElseThrow());
        RpgWorldView.go(server, connection, column, 0, (float) Math.toDegrees(Math.atan2(-(on.getX() - column.getX()), on.getZ() - column.getZ())), 4);
    }

    /** Looks at him. */
    private void face() {
        double[] at = server.computeOnServer(s -> Ambushes.ambushes().before(player(s)).map(boss -> new double[] {boss.getX(), boss.getZ()}).orElse(null));
        if (at == null) return;
        context.runOnClient(c -> {
            c.player.setYRot((float) Math.toDegrees(Math.atan2(-(at[0] - c.player.getX()), at[1] - c.player.getZ())));
            c.player.setXRot(4);
        });
        context.waitTicks(2);
    }

    private boolean boss(java.util.function.Predicate<Boss> is) {
        return server.computeOnServer(s -> Ambushes.ambushes().before(player(s)).filter(is).isPresent());
    }

    private Optional<String> phase() {
        return server.computeOnServer(s -> Ambushes.ambushes().phase(player(s)));
    }

    private int stage() {
        return server.computeOnServer(s -> QuestModule.quests().current(player(s)).orElseThrow().index());
    }

    private int tick() {
        return server.computeOnServer(MinecraftServer::getTickCount);
    }

    private void asks(String stage) {
        String text = server.computeOnServer(s -> QuestModule.quests().objective(player(s)).map(Object::toString).orElse(""));
        if (!text.contains("quest.rpgmod." + stage)) throw new AssertionError("the objective should be " + stage + ", is " + text);
    }

    private void picture(String what) {
        context.runOnClient(c -> c.gui.toastManager().clear());
        context.takeScreenshot("ambushview-%02d-%s".formatted(shot++, what));
    }

    private void say(String what) {
        System.out.println("RPG_AMBUSHVIEW " + what);
    }

    private void until(String what, int most, BooleanSupplier done) {
        for (int i = 0; i < most; i += 2) {
            if (done.getAsBoolean()) return;
            context.waitTicks(2);
        }
        throw new AssertionError(what + ": not within " + most / 20 + " seconds, in " + phase() + ", at stage " + stage());
    }
}
