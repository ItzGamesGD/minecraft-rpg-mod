package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.npc.Npcs;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import java.util.Properties;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.phys.AABB;

/**
 * Decision 0026 in the real 'RPG' world: the smith appears in front of the smithy of the plains capital, and there is
 * still only one after the player has been far away. Photographs the spot. Opt-in with {@code -Drpgmod.smithview=true}.
 */
public final class SmithViewClientTest implements FabricClientGameTest {
    private static final long SEED = 20261222L;
    private static final int CHUNK_TIMEOUT = 20 * 240;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.smithview")) {
            System.out.println("RPG_SMITHVIEW_SKIPPED (set -Drpgmod.smithview=true to run)");
            return;
        }
        System.setProperty("rpgmod.classSelect.autoOpen", "false");
        Properties properties = new Properties();
        properties.setProperty("online-mode", "false");
        properties.setProperty("difficulty", "peaceful");
        properties.setProperty("max-tick-time", "-1");
        properties.setProperty("view-distance", "8");
        ResourceKey<WorldPreset> rpg = ResourceKey.create(Registries.WORLD_PRESET, Identifier.fromNamespaceAndPath("rpgmod", "rpg"));
        try (TestDedicatedServerContext server = context.worldBuilder()
                .setUseConsistentSettings(false)
                .adjustSettings(creator -> {
                    Holder<WorldPreset> preset = creator.getSettings().worldgenLoadContext()
                            .lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(rpg);
                    creator.setWorldType(new WorldCreationUiState.WorldTypeEntry(preset));
                    creator.setSeed(Long.toString(SEED));
                })
                .createServer(properties);
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            PlaceLookup.Anchor anchor = server.computeOnServer(s -> {
                command(s, "time set 6000");
                command(s, "weather clear");
                player(s).setGameMode(GameType.CREATIVE);
                return new RpgWorld().anchor(s, "plains_town").orElseThrow();
            });
            // The smith stands at (-50, -6) of the plan and faces east, away from the door.
            BlockPos smith = anchor.column(-50, -6);
            go(context, server, connection, anchor.column(-45, -5), anchor.yaw(95));
            wait(context, server, smith);
            shot(context, connection, "smithview-01-front");
            go(context, server, connection, anchor.column(-36, 2), anchor.yaw(128));
            context.waitTicks(40);
            shot(context, connection, "smithview-02-street");

            go(context, server, connection, anchor.column(-500, 0), 0);
            context.waitFor(c -> smiths(c.level.entitiesForRendering()) == 0, CHUNK_TIMEOUT);
            go(context, server, connection, anchor.column(-45, -5), anchor.yaw(95));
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

    private static void go(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
                           BlockPos column, float yaw) {
        server.runOnServer(s -> {
            var level = s.overworld();
            level.getChunk(column.getX() >> 4, column.getZ() >> 4);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
            player(s).teleportTo(level, column.getX() + 0.5, y, column.getZ() + 0.5, java.util.Set.<Relative>of(), yaw, 8.0F, true);
        });
        connection.waitForClientboundPackets();
    }

    private static void shot(ClientGameTestContext context, TestDedicatedServerConnection connection, String name) {
        connection.waitForChunksRender(false, CHUNK_TIMEOUT);
        context.waitTicks(20);
        context.runOnClient(c -> c.gui.toastManager().clear());
        context.takeScreenshot(name);
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static void command(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }
}
