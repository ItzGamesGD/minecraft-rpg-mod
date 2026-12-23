package dev.itzgamesgd.rpgmod.gametest.world;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.zone.structure.SiteStructure;
import java.util.Properties;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Stands structures up in an empty world and photographs their rooms from inside (decision 0030). Opt-in:
 * {@code -Drpgmod.rooms=<structure>@x,y,z,yaw,pitch;x,y,z,yaw,pitch+<structure>@...}, coordinates as in the builders.
 * {@code python tools/structures/rpg/views.py} prints that text.
 */
public final class RoomViewClientTest implements FabricClientGameTest {
    /** Height of the builders' ground layer. */
    private static final int GROUND = 100;
    private static final int CHUNK_TIMEOUT = 20 * 120;

    @Override
    public void runTest(ClientGameTestContext context) {
        String wanted = System.getProperty("rpgmod.rooms", "");
        if (wanted.isEmpty()) {
            System.out.println("RPG_ROOMS_SKIPPED (set -Drpgmod.rooms=... to run)");
            return;
        }
        System.setProperty("rpgmod.classSelect.autoOpen", "false");
        Properties properties = new Properties();
        properties.setProperty("online-mode", "false");
        properties.setProperty("difficulty", "peaceful");
        properties.setProperty("max-tick-time", "-1");
        properties.setProperty("view-distance", "6");
        try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties);
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> {
                c.options.renderDistance().set(6);
                c.options.fov().set(95);
            });
            context.getInput().pressKey(InputConstants.KEY_F1);
            server.runOnServer(s -> {
                command(s, "time set 6000");
                command(s, "gamerule advance_time false");
                command(s, "weather clear");
                player(s).setGameMode(GameType.SPECTATOR);
            });
            int west = 0;
            for (String site : wanted.split("\\+")) {
                String id = site.substring(0, site.indexOf('@'));
                int x = west;
                server.runOnServer(s -> build(s.overworld(), id, x));
                int n = 0;
                for (String view : site.substring(site.indexOf('@') + 1).split(";")) {
                    double[] at = java.util.Arrays.stream(view.split(",")).mapToDouble(Double::parseDouble).toArray();
                    server.runOnServer(s -> player(s).teleportTo(s.overworld(), x + at[0] + 0.5, GROUND + at[1], at[2] + 0.5,
                            java.util.Set.<Relative>of(), (float) at[3], (float) at[4], true));
                    connection.waitForClientboundPackets();
                    // The ground around has to arrive before one can wait for it to be drawn.
                    context.waitFor(c -> arrived(c, x + at[0], at[2]), CHUNK_TIMEOUT);
                    connection.waitForChunksRender(false, CHUNK_TIMEOUT);
                    context.waitTicks(10);
                    context.runOnClient(c -> c.gui.toastManager().clear());
                    context.takeScreenshot("room-%s-%02d".formatted(id, ++n));
                }
                west += 512;
            }
            System.out.println("RPG_ROOMS_COMPLETE");
        }
    }

    private static boolean arrived(Minecraft client, double x, double z) {
        int cx = (int) Math.floor(x) >> 4;
        int cz = (int) Math.floor(z) >> 4;
        if (client.player.chunkPosition().x() != cx || client.player.chunkPosition().z() != cz) return false;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) if (!client.level.getChunkSource().hasChunk(cx + dx, cz + dz)) return false;
        }
        return true;
    }

    private static void build(ServerLevel level, String id, int x) {
        var structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .getValueOrThrow(net.minecraft.resources.ResourceKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath("rpgmod", id)));
        for (SiteStructure.Part part : ((SiteStructure) structure).parts()) {
            StructureTemplate template = level.getStructureTemplateManager().getOrCreate(part.template());
            BlockPos at = new BlockPos(x, GROUND, 0).offset(part.offset());
            for (int cx = at.getX() >> 4; cx <= at.getX() + template.getSize().getX() >> 4; cx++) {
                for (int cz = at.getZ() >> 4; cz <= at.getZ() + template.getSize().getZ() >> 4; cz++) level.getChunk(cx, cz);
            }
            template.placeInWorld(level, at, at, new StructurePlaceSettings().setKnownShape(true), RandomSource.create(1), 2 | 16);
        }
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static void command(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }
}
