package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.client.zone.BarrierWalls;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * Decision 0039 in a real new 'RPG' world, at the border between the forest and the desert: a survival player walks into
 * the wall and stops, one who gets past it is put back, and once it is opened the same walk goes through. Opt-in with
 * {@code -Drpgmod.barrierview=true}.
 */
public final class BarrierViewClientTest implements FabricClientGameTest {
    private static final int HEIGHT = 150;

    private ClientGameTestContext context;
    private TestDedicatedServerContext server;
    private TestDedicatedServerConnection connection;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.barrierview")) {
            System.out.println("RPG_BARRIERVIEW_SKIPPED (set -Drpgmod.barrierview=true to run)");
            return;
        }
        System.setProperty("rpgmod.classSelect.autoOpen", "false");
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext started = RpgWorldView.create(context, "peaceful");
             TestDedicatedServerConnection joined = started.connect()) {
            this.context = context;
            server = started;
            connection = joined;
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            RegionLayout layout = server.computeOnServer(s -> RpgWorld.layout(s).orElseThrow());
            // The desert is west of the forest; the border is a circle around the middle.
            int border = (int) -Math.round(layout.centerRadius());
            server.runOnServer(s -> {
                RpgWorldView.command(s, "time set 6000");
                RpgWorldView.command(s, "weather clear");
                RpgWorldView.command(s, "gamerule advance_time false");
                // Not even whoever has beaten the bandit chief gets there (decision 0078).
                RpgWorldView.command(s, "rpgmod unlock give @a bandit_chief_down");
                RpgWorldView.player(s).setGameMode(GameType.SURVIVAL);
                for (BlockPos at : BlockPos.betweenClosed(border - 14, HEIGHT - 1, -6, border + 14, HEIGHT - 1, 6)) s.overworld().setBlockAndUpdate(at, Blocks.SMOOTH_STONE.defaultBlockState());
            });
            // As the land is there: from the forest's bank of the river, looking at the desert.
            server.runOnServer(s -> RpgWorldView.player(s).setGameMode(GameType.CREATIVE));
            RpgWorldView.go(context, server, connection, new BlockPos(border + 16, 0, 0), 60);
            context.waitFor(c -> BarrierWalls.size() > 0, 200);
            RpgWorldView.shot(context, connection, "barrierview-00-river");
            server.runOnServer(s -> RpgWorldView.player(s).setGameMode(GameType.SURVIVAL));
            stand(border + 10);
            RpgWorldView.shot(context, connection, "barrierview-01-wall");
            walkWest(80);
            double stopped = x();
            if (stopped < border - 0.2 || stopped > border + 2) throw new AssertionError("the walk should end at the wall near " + border + ", ended at " + stopped);
            // The words come every three seconds and fade in between.
            context.waitTicks(30);
            context.takeScreenshot("barrierview-02-at-the-wall");
            // Past it, as with a boat or a pearl: put back.
            stand(border - 8);
            context.waitTicks(20);
            double back = x();
            if (back < border) throw new AssertionError("someone past the wall should be put back, is at " + back);
            // Opened, the same walk goes through.
            server.runOnServer(s -> RpgWorldView.command(s, "rpgmod unlock give @a outer_regions_open"));
            stand(border + 6);
            context.waitTicks(20);
            if (context.computeOnClient(c -> BarrierWalls.size()) != 0) throw new AssertionError("an open barrier should not be shown");
            walkWest(50);
            if (x() > border - 3) throw new AssertionError("the walk should go through now, ended at " + x());
            RpgWorldView.shot(context, connection, "barrierview-03-through");
            // And closed again, whoever is inside is put out.
            server.runOnServer(s -> RpgWorldView.command(s, "rpgmod unlock take @a outer_regions_open"));
            context.waitTicks(20);
            if (x() < border) throw new AssertionError("closing should put the player out, is at " + x());
            System.out.println("RPG_BARRIERVIEW_COMPLETE stopped at " + stopped + ", put back to " + back + ", border " + border);
        }
    }

    private void stand(int x) {
        server.runOnServer(s -> RpgWorldView.player(s).teleportTo(s.overworld(), x + 0.5, HEIGHT, 0.5, java.util.Set.<Relative>of(), 90, 0, true));
        connection.waitForClientboundPackets();
        context.waitTicks(10);
    }

    private void walkWest(int ticks) {
        context.runOnClient(c -> {
            c.player.setYRot(90);
            c.player.setXRot(0);
        });
        context.getInput().holdKey(o -> o.keyUp);
        context.waitTicks(ticks);
        context.getInput().releaseKey(o -> o.keyUp);
        context.waitTicks(5);
    }

    private double x() {
        return server.computeOnServer(s -> RpgWorldView.player(s).getX());
    }
}
