package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.client.quest.QuestTracker;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;

/**
 * Decision 0037 in a real new 'RPG' world: the arrow turns towards the village as the player turns, stays below boss
 * bars, and is there only in first person and only while the objective is to get somewhere. Opt-in with
 * {@code -Drpgmod.trackerview=true}.
 */
public final class TrackerViewClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.trackerview")) {
            System.out.println("RPG_TRACKERVIEW_SKIPPED (set -Drpgmod.trackerview=true to run)");
            return;
        }
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "peaceful");
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            server.runOnServer(s -> {
                RpgWorldView.command(s, "time set 2000");
                RpgWorldView.command(s, "weather clear");
            });
            context.waitTicks(30);
            expect(context, null, "before there is a class");
            server.runOnServer(s -> RpgWorldView.command(s, "execute as @a run rpgmod class choose swordsman"));
            // In the glade, where nobody turns up and ends a stage: to the first fight, to the leader, after the young man.
            for (int stage = 1; stage <= 3; stage++) arrowAfterSkip(context, server, stage);

            PlaceLookup.Anchor village = server.computeOnServer(s -> new RpgWorld().anchor(s, "forest_village").orElseThrow());
            BlockPos road = village.column(0, 90);
            float there = (float) Math.toDegrees(Math.atan2(-(village.x() - road.getX()), village.z() - road.getZ()));
            // Turning left leaves the village on the right.
            float[][] looks = {{0, 0}, {-60, 0}, {110, 0}, {180, 0}, {0, 60}, {-60, -30}};
            for (int i = 0; i < looks.length; i++) {
                RpgWorldView.go(server, connection, road, 0, there + looks[i][0], looks[i][1]);
                context.waitTicks(30);
                expect(context, -looks[i][0], "turned by " + looks[i][0]);
                RpgWorldView.shot(context, connection, "trackerview-%02d".formatted(i + 1));
            }
            RpgWorldView.go(server, connection, road, 0, there - 60, 0);
            server.runOnServer(s -> bar(s, "one", "산적 두목"));
            context.waitTicks(20);
            RpgWorldView.shot(context, connection, "trackerview-07-boss-bar");
            server.runOnServer(s -> bar(s, "two", "둘째"));
            context.waitTicks(20);
            RpgWorldView.shot(context, connection, "trackerview-08-two-bars");

            context.runOnClient(c -> c.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            context.waitTicks(5);
            expect(context, null, "in third person");
            context.takeScreenshot("trackerview-09-third-person");
            context.runOnClient(c -> c.options.setCameraType(CameraType.FIRST_PERSON));
            context.waitTicks(5);
            expect(context, 60F, "back in first person");

            // To talk to the guard, to kill, to deliver, to the capital: always (decision 0043).
            for (int stage = 4; stage <= 7; stage++) arrowAfterSkip(context, server, stage);
            System.out.println("RPG_TRACKERVIEW_COMPLETE");
        }
    }

    private static void arrowAfterSkip(ClientGameTestContext context, TestDedicatedServerContext server, int stage) {
        server.runOnServer(s -> RpgWorldView.command(s, "execute as @a run rpgmod quest skip @s"));
        context.waitTicks(25);
        int now = server.computeOnServer(s -> QuestModule.quests().current(RpgWorldView.player(s)).orElseThrow().index());
        if (now != stage) throw new AssertionError("expected stage " + stage + ", got " + now);
        boolean shown = context.computeOnClient(c -> QuestTracker.INSTANCE.angle(1).isPresent());
        if (!shown) throw new AssertionError("stage " + stage + " does not show the arrow");
        if (stage == 4) context.takeScreenshot("trackerview-10-talk-stage");
    }

    private static void bar(net.minecraft.server.MinecraftServer server, String id, String name) {
        RpgWorldView.command(server, "bossbar add rpgmod:" + id + " \"" + name + "\"");
        RpgWorldView.command(server, "bossbar set rpgmod:" + id + " players @a");
        RpgWorldView.command(server, "bossbar set rpgmod:" + id + " value 70");
    }

    /** The arrow points about this far to the right, or is not there at all. */
    private static void expect(ClientGameTestContext context, Float angle, String when) {
        Float found = context.computeOnClient(c -> QuestTracker.INSTANCE.angle(1).orElse(null));
        boolean right = angle == null || found == null ? angle == found : Math.abs(net.minecraft.util.Mth.wrapDegrees(found - angle)) < 3;
        if (!right) throw new AssertionError(when + ": expected " + angle + ", got " + found);
    }
}
