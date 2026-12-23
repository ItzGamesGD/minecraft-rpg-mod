package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.npc.Npcs;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;

/**
 * Decision 0026 in the real 'RPG' world: the smith appears in front of the smithy of the plains capital, and there is
 * still only one after the player has been far away. Photographs the spot. Opt-in with {@code -Drpgmod.smithview=true}.
 */
public final class SmithViewClientTest implements FabricClientGameTest {
    private static final int CHUNK_TIMEOUT = RpgWorldView.CHUNK_TIMEOUT;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.smithview")) {
            System.out.println("RPG_SMITHVIEW_SKIPPED (set -Drpgmod.smithview=true to run)");
            return;
        }
        System.setProperty("rpgmod.classSelect.autoOpen", "false");
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "peaceful");
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            PlaceLookup.Anchor anchor = server.computeOnServer(s -> {
                RpgWorldView.command(s, "time set 6000");
                RpgWorldView.command(s, "weather clear");
                RpgWorldView.player(s).setGameMode(GameType.CREATIVE);
                return new RpgWorld().anchor(s, "plains_town").orElseThrow();
            });
            // The smith stands at (-50, -6) of the plan and faces east, away from the door.
            BlockPos smith = anchor.column(-50, -6);
            RpgWorldView.go(context, server, connection, anchor.column(-45, -5), anchor.yaw(95));
            wait(context, server, smith);
            RpgWorldView.shot(context, connection, "smithview-01-front");
            RpgWorldView.go(context, server, connection, anchor.column(-36, 2), anchor.yaw(128));
            context.waitTicks(40);
            RpgWorldView.shot(context, connection, "smithview-02-street");
            // The guard outside the south gate (decision 0031).
            RpgWorldView.go(context, server, connection, anchor.column(1, 96), anchor.yaw(-155));
            wait(context, server, anchor.column(4, 90));
            RpgWorldView.shot(context, connection, "smithview-03-guard");

            RpgWorldView.go(context, server, connection, anchor.column(-500, 0), 0);
            context.waitFor(c -> smiths(c.level.entitiesForRendering()) == 0, CHUNK_TIMEOUT);
            RpgWorldView.go(context, server, connection, anchor.column(-45, -5), anchor.yaw(95));
            wait(context, server, smith);
            context.waitTicks(100);
            int count = server.computeOnServer(s -> count(s, smith));
            if (count != 1) throw new AssertionError("after coming back there should be one smith, got " + count);
            System.out.println("RPG_SMITHVIEW_COMPLETE " + smith.toShortString());
        }
    }

    private static int smiths(Iterable<net.minecraft.world.entity.Entity> entities) {
        int count = 0;
        for (var entity : entities) if (entity instanceof Mannequin) count++;
        return count;
    }

    private static int count(MinecraftServer server, BlockPos column) {
        return server.overworld().getEntitiesOfClass(Mannequin.class,
                new AABB(column.getX() - 4, -64, column.getZ() - 4, column.getX() + 5, 320, column.getZ() + 5),
                m -> Npcs.idOf(m).isPresent()).size();
    }

    private static void wait(ClientGameTestContext context, TestDedicatedServerContext server, BlockPos smith) {
        for (int i = 0; i < CHUNK_TIMEOUT / 20; i++) {
            if (server.computeOnServer(s -> count(s, smith)) == 1) return;
            context.waitTicks(20);
        }
        throw new AssertionError("the smith did not appear at " + smith.toShortString());
    }
}
