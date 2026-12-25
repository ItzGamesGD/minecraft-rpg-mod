package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.client.zone.DungeonScreen;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import dev.itzgamesgd.rpgmod.zone.ZoneModule;
import dev.itzgamesgd.rpgmod.zone.dungeon.DungeonRun;
import dev.itzgamesgd.rpgmod.zone.dungeon.Dungeons;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/**
 * Decision 0055, as a player sees it: the gate, the window, the rooms one after the other, the reward, and the way out.
 * Runs only with {@code -Drpgmod.dungeonview=true}.
 */
public final class DungeonViewClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.dungeonview")) {
            System.out.println("RPG_DUNGEONVIEW_SKIPPED (set -Drpgmod.dungeonview=true to run)");
            return;
        }
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "normal");
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            PlaceLookup.Anchor ground = server.computeOnServer(s -> {
                RpgWorldView.command(s, "execute as @a run rpgmod class choose swordsman");
                QuestSkips.to(RpgWorldView.player(s), "guild_start", 0);
                RpgWorldView.player(s).getAbilities().invulnerable = true;
                RpgWorldView.player(s).onUpdateAbilities();
                return new RpgWorld().anchor(s, "forest_hunting").orElseThrow();
            });
            RpgWorldView.go(context, server, connection, ground.column(4, 41), ground.yaw(-90));
            context.waitTicks(90);
            RpgWorldView.shot(context, connection, "dungeonview-01-entrance");
            RpgWorldView.go(context, server, connection, ground.column(12, 39), ground.yaw(-90));
            RpgWorldView.shot(context, connection, "dungeonview-02-gate");
            RpgWorldView.go(context, server, connection, ground.column(14, 39), ground.yaw(-90));
            context.waitTicks(10);
            context.getInput().pressKey(options -> options.keyUse);
            context.waitFor(c -> c.gui.screen() instanceof DungeonScreen);
            context.waitTicks(5);
            context.takeScreenshot("dungeonview-03-window");
            ScreenClicks.click(context, "들어가기");
            context.waitFor(c -> c.gui.screen() == null && c.level.dimension() == Dungeons.DIMENSION, RpgWorldView.CHUNK_TIMEOUT);
            context.waitTicks(20);
            RpgWorldView.shot(context, connection, "dungeonview-04-entry");
            stand(server, 0, 0, -3, 0);
            RpgWorldView.shot(context, connection, "dungeonview-05-way-out");
            stand(server, 1, 0, 9, 180);
            context.waitTicks(6);
            context.takeScreenshot("dungeonview-06-first-wave");
            slay(context, server);
            slay(context, server);
            stand(server, 1, 0, 0, 180);
            RpgWorldView.shot(context, connection, "dungeonview-07-door");
            stand(server, 2, 0, 12, 180);
            slay(context, server);
            context.waitTicks(10);
            context.takeScreenshot("dungeonview-08-last-wave");
            slay(context, server);
            context.waitTicks(25);
            context.takeScreenshot("dungeonview-09-cleared");
            boolean won = server.computeOnServer(s -> run(s.getPlayerList().getPlayers().getFirst()).won());
            if (!won) throw new AssertionError("it is not cleared");
            stand(server, 2, 0, 3, 180);
            context.waitTicks(30);
            context.takeScreenshot("dungeonview-10-out");
            context.getInput().pressKey(options -> options.keyUse);
            context.waitFor(c -> c.level.dimension() != Dungeons.DIMENSION, RpgWorldView.CHUNK_TIMEOUT);
            RpgWorldView.shot(context, connection, "dungeonview-11-back");
            System.out.println("RPG_DUNGEONVIEW_COMPLETE");
        }
    }

    private static DungeonRun run(ServerPlayer player) {
        return ZoneModule.dungeons().run(player).orElseThrow();
    }

    /** Puts the player into a room, so far from its middle. */
    private static void stand(TestDedicatedServerContext server, int room, int dx, int dz, float yaw) {
        server.runOnServer(s -> {
            ServerPlayer player = RpgWorldView.player(s);
            BlockPos at = run(player).middle(room).offset(dx, 0, dz);
            player.teleportTo(player.level(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), yaw, 0, true);
        });
    }

    /** Waits for whom it brings out, and lets them all fall. */
    private static void slay(ClientGameTestContext context, TestDedicatedServerContext server) {
        for (int i = 0; i < 40 && server.computeOnServer(s -> run(RpgWorldView.player(s)).mobs().isEmpty()); i++) context.waitTicks(2);
        server.runOnServer(s -> run(RpgWorldView.player(s)).slay(RpgWorldView.player(s).level()));
        context.waitTicks(4);
    }
}
