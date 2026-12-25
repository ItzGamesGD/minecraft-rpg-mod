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
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.GameType;

/** Decision 0061 in the real 'RPG' world: the people of both towns, and the knight before and after five goblins. Opt-in with {@code -Drpgmod.townsfolkview=true}. */
public final class TownsfolkViewClientTest implements FabricClientGameTest {
    /** Where to stand (x, z, blocks above the street) and look (yaw in the plan, pitch). */
    private record View(String name, int x, int z, int above, float yaw, float pitch) {
    }

    private static final View[] KINGDOM = {
        new View("market", 4, 32, 0, -90, 4), new View("stall", 15, 30, 0, 180, 0), new View("square", 0, 30, 1, 180, 4), new View("table", -15, 14, 0, 180, 8),
        new View("street", 0, 60, 2, 180, 8), new View("cathedral", 26, 0, 0, -90, 0), new View("castle", 0, -25, 0, 180, 0), new View("above", 0, 50, 24, 180, 40)};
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
            RpgWorldView.go(context, server, connection, town.column(-33, 0), town.yaw(180));
            RpgWorldView.shot(context, connection, "townsfolk-01-arrived");
            hear(context, server, "say.rpgmod.royal_knight.4");
            context.takeScreenshot("townsfolk-02-knight-before");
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
            // The first passer-by who knows the way.
            RpgWorldView.go(context, server, connection, town.column(3, 50), town.yaw(180));
            hear(context, server, "say.rpgmod.imperial_capital.walker_1.0");
            context.waitTicks(8);
            context.takeScreenshot("townsfolk-20-the-way");
            if (context.computeOnClient(c -> SpeechHud.INSTANCE.shown().isEmpty())) throw new AssertionError("the words are not on the screen");
            // Whoever is touched answers in the window.
            server.runOnServer(s -> {
                ServerPlayer player = RpgWorldView.player(s);
                Mannequin near = player.level().getEntitiesOfClass(Mannequin.class, player.getBoundingBox().inflate(5.5)).stream()
                        .min(Comparator.comparingDouble(player::distanceToSqr)).orElseThrow();
                if (!NpcModule.townsfolk().touched(player, near)) throw new AssertionError("nobody answers");
            });
            context.waitFor(c -> c.gui.screen() instanceof DialogueScreen);
            context.waitTicks(50);
            context.takeScreenshot("townsfolk-21-asked");
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            context.waitFor(c -> c.gui.screen() == null);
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

    /** Waits until someone says this. */
    private static void hear(ClientGameTestContext context, TestDedicatedServerContext server, String key) {
        String wanted = context.computeOnClient(c -> Component.translatable(key).getString());
        for (int i = 0; i < 1800; i += 5) {
            context.waitTicks(5);
            String said = server.computeOnServer(s -> NpcModule.townsfolk().words(RpgWorldView.player(s)).map(words -> words.toString()).orElse(""));
            if (said.contains(key)) return;
        }
        throw new AssertionError("nobody said " + wanted);
    }
}
