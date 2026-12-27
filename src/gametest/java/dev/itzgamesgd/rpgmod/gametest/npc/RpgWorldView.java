package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.gametest.playloop.PlayLoopClientCapture;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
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
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.phys.Vec3;

/** What the client tests that look around in the real 'RPG' world share. */
public final class RpgWorldView {
    private static final Map<Identifier, Integer> HEARD = new HashMap<>();
    static final int CHUNK_TIMEOUT = 20 * 240;
    /** The mod's own files, wherever the game runs. */
    static final String RESOURCES = System.getProperty("rpgmod.view.resources", "../../../src/main/resources");
    /** Another one with {@code -Drpgmod.view.seed}: the places stay where they are, the land between them does not. */
    private static final long SEED = Long.getLong("rpgmod.view.seed", 20261222L);

    private RpgWorldView() {
    }

    /** A new 'RPG' world on a dedicated server, without the class selection in front of the pictures. */
    public static TestDedicatedServerContext create(ClientGameTestContext context, String difficulty) {
        System.setProperty("rpgmod.classSelect.autoOpen", "false");
        Properties properties = new Properties();
        properties.setProperty("online-mode", "false");
        properties.setProperty("difficulty", difficulty);
        properties.setProperty("server-port", System.getProperty("rpgmod.view.port", "25565"));
        properties.setProperty("max-tick-time", "-1");
        properties.setProperty("view-distance", "8");
        ResourceKey<WorldPreset> rpg = ResourceKey.create(Registries.WORLD_PRESET, Identifier.fromNamespaceAndPath("rpgmod", "rpg"));
        return context.worldBuilder()
                .setUseConsistentSettings(false)
                .adjustSettings(creator -> {
                    Holder<WorldPreset> preset = creator.getSettings().worldgenLoadContext()
                            .lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(rpg);
                    creator.setWorldType(new WorldCreationUiState.WorldTypeEntry(preset));
                    creator.setSeed(Long.toString(SEED));
                })
                .createServer(properties);
    }

    /** Shows the game in Korean, as its players see it. */
    public static void korean(ClientGameTestContext context) {
        PlayLoopClientCapture.useLanguage(context, "ko_kr");
    }

    /** Turns the music on, which tests leave off, and writes down when what is heard: milliseconds, sound, how far away. */
    public static void listen(ClientGameTestContext context) {
        context.runOnClient(c -> {
            c.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(1.0);
            c.getSoundManager().addListener((sound, event, range) -> {
                HEARD.merge(sound.getIdentifier(), 1, Integer::sum);
                System.out.printf("RPG_HEARD %d %s %.1f%n", System.nanoTime() / 1_000_000, sound.getIdentifier(),
                        sound.isRelative() || c.player == null ? 0 : c.player.position().distanceTo(new Vec3(sound.getX(), sound.getY(), sound.getZ())));
            });
        });
    }

    /** How many times it has been heard since {@link #listen}; something that goes round is told of again and again. */
    static int heard(ClientGameTestContext context, Identifier sound) {
        return context.computeOnClient(c -> HEARD.getOrDefault(sound, 0));
    }

    /** Puts the player on the ground of a column. */
    static void go(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
                   BlockPos column, float yaw) {
        go(server, connection, column, 0, yaw, 8.0F);
    }

    static void go(TestDedicatedServerContext server, TestDedicatedServerConnection connection, BlockPos column, int above, float yaw, float pitch) {
        server.runOnServer(s -> {
            var level = s.overworld();
            level.getChunk(column.getX() >> 4, column.getZ() >> 4);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()) + above;
            player(s).teleportTo(level, column.getX() + 0.5, y, column.getZ() + 0.5, java.util.Set.<Relative>of(), yaw, pitch, true);
        });
        connection.waitForClientboundPackets();
    }

    static void shot(ClientGameTestContext context, TestDedicatedServerConnection connection, String name) {
        context.waitTicks(10);
        context.waitFor(c -> {
            var at = c.player.chunkPosition();
            for (int dx = -5; dx <= 5; dx++) {
                for (int dz = -5; dz <= 5; dz++) if (!c.level.getChunkSource().hasChunk(at.x() + dx, at.z() + dz)) return false;
            }
            return true;
        }, CHUNK_TIMEOUT);
        connection.waitForChunksRender(false, CHUNK_TIMEOUT);
        context.waitTicks(20);
        context.runOnClient(c -> c.gui.toastManager().clear());
        context.takeScreenshot(name);
    }

    public static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    public static void command(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }
}
