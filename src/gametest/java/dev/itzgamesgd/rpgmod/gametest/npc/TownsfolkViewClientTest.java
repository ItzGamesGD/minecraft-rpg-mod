package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.npc.DialogueScreen;
import dev.itzgamesgd.rpgmod.client.npc.SpeechHud;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.level.hunting.KillCount;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;

/** Decision 0061 in the real 'RPG' world: the people of both towns, and the knight before and after five goblins. Opt-in with {@code -Drpgmod.townsfolkview=true}. */
public final class TownsfolkViewClientTest implements FabricClientGameTest {
    /** Where to stand (x, z, blocks above the street) and look (yaw in the plan, pitch). */
    private record View(String name, int x, int z, int above, float yaw, float pitch) {
    }

    private static final View[] KINGDOM = {
        new View("market", 4, 32, 0, -90, 4), new View("stall", 15, 30, 0, 180, 0), new View("square", 0, 30, 1, 180, 4), new View("table", -15, 14, 0, 180, 8),
        new View("street", 0, 60, 2, 180, 8), new View("cathedral", 26, 0, 0, -90, 0), new View("castle", 0, -25, 0, 180, 0), new View("above", 0, 50, 24, 180, 40)};
    /** The outer city of decision 0086, inside its houses too: here `above` counts from the street before the gate. */
    private static final View[] OUTER = {
        new View("outer-gate", 0, 200, 3, 180, 0), new View("outer-street", 0, 164, 2, 180, 2), new View("west-market", -33, 142, 1, 180, 4), new View("inn", -50, 117, 1, 90, -8),
        new View("inn-room", -70, 121, 0, 150, 8), new View("barracks", -112, -36, 3, 90, 8), new View("barracks-inside", -150, -30, 0, 180, 6), new View("smiths", -100, 16, 1, 90, 0),
        new View("palace-street", 0, -92, 2, 180, -6), new View("palace-garden", 52, -106, 3, 120, 0), new View("throne", 0, -124, 1, 180, 2), new View("palace-room", 38, -133, 0, 40, 8),
        new View("palace-passage", 56, -140, 0, 90, 4), new View("abbey", 96, 0, 2, -90, -8), new View("abbey-inside", 106, 0, 0, -90, 0), new View("cloister", 154, 22, 2, 180, 8),
        new View("houses", 74, 74, 2, -135, 4), new View("postern", -34, -66, 0, 147, 0),
        new View("above-south", 0, 190, 80, 180, 35), new View("above-palace", 40, -60, 50, 160, 30), new View("above-west", -40, 40, 60, 100, 30)};
    private static final View[] VILLAGE = {
        new View("village-square", 0, 14, 1, 180, 6), new View("village-inn", 3, 18, 0, -90, 6), new View("village-pond", -1, -20, 0, 90, 6)};

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.townsfolkview")) {
            System.out.println("RPG_TOWNSFOLKVIEW_SKIPPED (set -Drpgmod.townsfolkview=true to run)");
            return;
        }
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "peaceful");
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            PlaceLookup.Anchor town = server.computeOnServer(s -> {
                RpgWorldView.command(s, "time set 5000");
                RpgWorldView.command(s, "execute as @a run rpgmod class choose swordsman");
                // Past the story of the forest, whose people would come along and talk here.
                QuestSkips.to(RpgWorldView.player(s), "guild_start", 0);
                RpgWorldView.player(s).setGameMode(GameType.CREATIVE);
                return new RpgWorld().anchor(s, "plains_town").orElseThrow();
            });
            if (Boolean.getBoolean("rpgmod.townsfolkview.outer")) {
                context.runOnClient(c -> c.options.renderDistance().set(20));
                BlockPos gate = town.column(0, 200);
                RpgWorldView.go(context, server, connection, gate, town.yaw(180));
                int street = server.computeOnServer(s -> s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, gate.getX(), gate.getZ()));
                for (View view : OUTER) {
                    BlockPos at = town.column(view.x(), view.z());
                    server.runOnServer(s -> {
                        RpgWorldView.player(s).getAbilities().flying = true;
                        RpgWorldView.player(s).onUpdateAbilities();
                        s.overworld().getChunk(at.getX() >> 4, at.getZ() >> 4);
                        RpgWorldView.player(s).teleportTo(s.overworld(), at.getX() + 0.5, street + view.above(), at.getZ() + 0.5, Set.of(), town.yaw(view.yaw()), view.pitch(), true);
                    });
                    connection.waitForClientboundPackets();
                    RpgWorldView.shot(context, connection, "townsfolk-2-" + view.name());
                }
                System.out.println("RPG_TOWNSFOLKVIEW_COMPLETE outer city");
                return;
            }
            RpgWorldView.go(context, server, connection, town.column(-33, 0), town.yaw(180));
            RpgWorldView.shot(context, connection, "townsfolk-01-arrived");
            // He only says what he has to say to whoever speaks to him.
            context.getInput().pressKey(options -> options.keyUse);
            context.waitFor(c -> c.gui.screen() instanceof DialogueScreen);
            context.waitTicks(60);
            context.takeScreenshot("townsfolk-02-knight-before");
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            context.waitFor(c -> c.gui.screen() == null);
            // Away, five goblins, and back.
            RpgWorldView.go(context, server, connection, town.column(0, 60), town.yaw(180));
            context.waitTicks(200);
            server.runOnServer(s -> KillCount.add(RpgWorldView.player(s), RpgIds.id("mossear_goblin"), 5));
            RpgWorldView.go(context, server, connection, town.column(-33, 0), town.yaw(180));
            context.waitTicks(20);
            context.getInput().pressKey(options -> options.keyUse);
            context.waitFor(c -> c.gui.screen() instanceof DialogueScreen);
            context.waitTicks(60);
            context.takeScreenshot("townsfolk-03-knight-after");
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            context.waitFor(c -> c.gui.screen() == null);
            for (View view : KINGDOM) look(context, server, connection, town, view);
            long[] times = server.computeOnServer(s -> s.getTickTimesNanos().clone());
            Arrays.sort(times);
            System.out.printf("RPG_TOWNSFOLKVIEW_TICK median %.2f ms, slowest %.2f ms%n", times[times.length / 2] / 1e6, times[times.length - 1] / 1e6);
            // Nobody talks to someone who only passes by.
            RpgWorldView.go(context, server, connection, town.column(3, 50), town.yaw(180));
            for (int i = 0; i < 400; i += 5) {
                context.waitTicks(5);
                if (context.computeOnClient(c -> SpeechHud.INSTANCE.shown().isPresent())) throw new AssertionError("somebody spoke without being asked");
            }
            // Whoever is touched answers with one line.
            server.runOnServer(s -> {
                ServerPlayer player = RpgWorldView.player(s);
                Mannequin near = player.level().getEntitiesOfClass(Mannequin.class, player.getBoundingBox().inflate(9)).stream()
                        .min(Comparator.comparingDouble(player::distanceToSqr)).orElseThrow();
                if (!NpcModule.townsfolk().touched(player, near)) throw new AssertionError("nobody answers");
                double x = near.getX() - player.getX(), z = near.getZ() - player.getZ();
                player.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), Set.of(), (float) Math.toDegrees(Math.atan2(-x, z)), 4, true);
            });
            context.waitFor(c -> c.gui.screen() instanceof DialogueScreen);
            context.waitTicks(80);
            context.takeScreenshot("townsfolk-21-asked");
            if (context.computeOnClient(c -> SpeechHud.INSTANCE.shown().isPresent())) throw new AssertionError("the answer is there twice");
            // Once it is read a click anywhere is enough.
            context.getInput().setCursorPos(20, 20);
            context.getInput().pressMouse(0);
            context.waitTicks(5);
            if (context.computeOnClient(c -> c.gui.screen() != null)) throw new AssertionError("there is more than one line");
            PlaceLookup.Anchor village = server.computeOnServer(s -> new RpgWorld().anchor(s, "forest_village").orElseThrow());
            for (View view : VILLAGE) look(context, server, connection, village, view);
            System.out.println("RPG_TOWNSFOLKVIEW_COMPLETE");
        }
    }

    private static void look(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection, PlaceLookup.Anchor place, View view) {
        // Flying, or whoever stands higher than the street falls.
        server.runOnServer(s -> {
            RpgWorldView.player(s).getAbilities().flying = true;
            RpgWorldView.player(s).onUpdateAbilities();
        });
        RpgWorldView.go(server, connection, place.column(view.x(), view.z()), view.above(), place.yaw(view.yaw()), view.pitch());
        context.waitTicks(30);
        RpgWorldView.shot(context, connection, "townsfolk-1-" + view.name());
    }
}
