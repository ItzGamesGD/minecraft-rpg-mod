package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.quest.ObjectiveHud;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/**
 * Decision 0036 in a real new 'RPG' world: the first quest from the village to its reward, with real clicks, and the
 * player leaves and comes back in the middle of counting goblins. Opt-in with {@code -Drpgmod.questview=true}.
 */
public final class QuestViewClientTest implements FabricClientGameTest {
    /** Where the two packs north of the village are along the first road, as their files say. */
    private static final int[] PACKS = {530, 585};

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.questview")) {
            System.out.println("RPG_QUESTVIEW_SKIPPED (set -Drpgmod.questview=true to run)");
            return;
        }
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "normal")) {
            PlaceLookup.Anchor village;
            try (TestDedicatedServerConnection connection = server.connect()) {
                context.waitFor(c -> c.player != null && c.level != null);
                context.runOnClient(c -> c.options.renderDistance().set(8));
                server.runOnServer(s -> {
                    RpgWorldView.command(s, "time set 6000");
                    RpgWorldView.command(s, "weather clear");
                    RpgWorldView.command(s, "execute as @a run rpgmod class choose swordsman");
                    // Goblins leave the pictures alone.
                    RpgWorldView.player(s).setGameMode(GameType.CREATIVE);
                });
                village = server.computeOnServer(s -> new RpgWorld().anchor(s, "forest_village").orElseThrow());
                RpgWorldView.go(server, connection, village.column(3, 57), 0, village.yaw(180), 4);
                context.waitTicks(20);
                // The road there is RoadViewClientTest's.
                server.runOnServer(s -> QuestSkips.to(RpgWorldView.player(s), "first_road", 3));
                context.waitTicks(100);
                expect(server, "3:0");
                RpgWorldView.shot(context, connection, "questview-01-guard");
                talk(context, "questview-02-guard-asks");
                context.setScreen(() -> null);
                expect(server, "4:0");
                // North, as the guard said, although another pack is nearer (decision 0043).
                context.waitTicks(25);
                int north = context.computeOnClient(c -> ObjectiveHud.INSTANCE.shown().orElseThrow().z());
                if (north > village.z()) throw new AssertionError("the arrow points south, at z " + north);

                walk(context, server, connection, PACKS[0]);
                RpgWorldView.shot(context, connection, "questview-03-goblins");
                kill(server, 2);
                context.waitTicks(10);
                context.takeScreenshot("questview-04-two-down");
                expect(server, "4:2");
                shows(context, "2/5");
            }
            // Out and in again.
            try (TestDedicatedServerConnection connection = server.connect()) {
                context.waitFor(c -> c.player != null && c.level != null);
                context.waitTicks(60);
                expect(server, "4:2");
                shows(context, "2/5");
                RpgWorldView.shot(context, connection, "questview-05-back");
                kill(server, 1);
                walk(context, server, connection, PACKS[1]);
                kill(server, 2);
                expect(server, "5:0");

                server.runOnServer(s -> {
                    ServerPlayer player = RpgWorldView.player(s);
                    Materials.take(player.getInventory(), "iron_scrap", Materials.count(player.getInventory(), "iron_scrap"));
                    player.getInventory().add(Materials.stack("iron_scrap", 2));
                });
                // The farmer looks this way from (33, 25).
                double facing = Math.toRadians(160);
                RpgWorldView.go(server, connection, village.column(33 + (int) Math.round(-3 * Math.sin(facing)), 25 + (int) Math.round(3 * Math.cos(facing))),
                        0, village.yaw(160 + 180), 4);
                context.waitTicks(120);
                shows(context, "2/3");
                RpgWorldView.shot(context, connection, "questview-06-farmer");
                talk(context, "questview-07-farmer-asks");
                ScreenClicks.click(context, "쇳조각 3개 건네주기");
                context.waitTicks(60);
                context.takeScreenshot("questview-08-not-enough");
                expect(server, "5:0");
                server.runOnServer(s -> RpgWorldView.player(s).getInventory().add(Materials.stack("iron_scrap", 1)));
                ScreenClicks.click(context, "쇳조각 3개 건네주기");
                context.waitTicks(60);
                context.takeScreenshot("questview-09-handed-over");
                expect(server, "6:0");
                context.setScreen(() -> null);

                int money = money(server);
                PlaceLookup.Anchor capital = server.computeOnServer(s -> new RpgWorld().anchor(s, "plains_town").orElseThrow());
                RpgWorldView.go(server, connection, capital.column(0, 92), 0, capital.yaw(180), 0);
                context.waitTicks(30);
                context.takeScreenshot("questview-10-finished");
                expect(server, "0:0");
                if (money(server) != money + 100) throw new AssertionError("paid " + (money(server) - money));
                context.waitTicks(25);
                String next = context.computeOnClient(c -> ObjectiveHud.INSTANCE.shown().orElseThrow().text().toString());
                if (!next.contains("guild_start.smith")) throw new AssertionError("the smith should come next, says " + next);
                System.out.println("RPG_QUESTVIEW_COMPLETE");
            }
        }
    }

    /** Right click on whoever is in front, and the whole first line. */
    private static void talk(ClientGameTestContext context, String shot) {
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
        context.waitFor(c -> c.gui.screen() != null);
        context.waitTicks(60);
        context.takeScreenshot(shot);
    }

    /** To where the pack comes into the world, and then close to it. */
    private static void walk(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection, int pack) {
        for (int before : new int[] {48, 14}) {
            BlockPos road = server.computeOnServer(s -> new RpgWorld().column(s, "forest_road", pack - before, 0).orElseThrow());
            BlockPos there = server.computeOnServer(s -> new RpgWorld().column(s, "forest_road", pack, 0).orElseThrow());
            float yaw = (float) Math.toDegrees(Math.atan2(-(there.getX() - road.getX()), there.getZ() - road.getZ()));
            RpgWorldView.go(server, connection, road, 0, yaw, 4);
            context.waitTicks(100);
        }
    }

    /** The nearest ones, which are all of the pack in front. */
    private static void kill(TestDedicatedServerContext server, int count) {
        server.runOnServer(s -> {
            ServerPlayer player = RpgWorldView.player(s);
            List<Goblin> near = s.overworld().getEntitiesOfClass(Goblin.class, player.getBoundingBox().inflate(32), Goblin::isAlive);
            if (near.size() < count) throw new AssertionError("only " + near.size() + " goblins near the player");
            near.stream().sorted(Comparator.comparingDouble(player::distanceToSqr)).limit(count).forEach(g -> g.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(player), 1000));
        });
    }

    private static int money(TestDedicatedServerContext server) {
        return server.computeOnServer(s -> PlayerProfiles.of(s).get(RpgWorldView.player(s).getUUID()).money(Currencies.GOLD));
    }

    private static void expect(TestDedicatedServerContext server, String where) {
        String found = server.computeOnServer(s -> QuestModule.quests().current(RpgWorldView.player(s)).map(c -> c.index() + ":" + c.count()).orElse("finished"));
        if (!found.equals(where)) throw new AssertionError("expected " + where + ", got " + found);
    }

    /** The objective on the client's screen ends with this. */
    private static void shows(ClientGameTestContext context, String end) {
        String text = context.computeOnClient(c -> ObjectiveHud.INSTANCE.shown().map(v -> v.text().getString()).orElse("nothing"));
        if (!text.endsWith(end)) throw new AssertionError("the screen says " + text + ", not " + end);
    }
}
