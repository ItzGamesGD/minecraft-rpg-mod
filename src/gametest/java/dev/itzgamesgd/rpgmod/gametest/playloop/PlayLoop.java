package dev.itzgamesgd.rpgmod.gametest.playloop;

import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/** What a {@link PlayLoopStep} gets: the client, the dedicated server, the connection and shared helpers. */
public final class PlayLoop {
    /** Floor height of the gray test platform. The player stands at {@code FLOOR_Y + 1}. */
    public static final int FLOOR_Y = 100;
    /** Half the side length of the gray test platform. */
    public static final int PLATFORM_RADIUS = 20;

    private final ClientGameTestContext client;
    private final TestDedicatedServerContext server;
    private final TestDedicatedServerConnection connection;
    private String currentStep = "setup";
    private int shotsInStep;
    private int totalShots;

    PlayLoop(ClientGameTestContext client, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
        this.client = client;
        this.server = server;
        this.connection = connection;
    }

    public ClientGameTestContext client() {
        return client;
    }

    public TestDedicatedServerContext server() {
        return server;
    }

    public TestDedicatedServerConnection connection() {
        return connection;
    }

    void beginStep(String stepId) {
        currentStep = stepId;
        shotsInStep = 0;
    }

    int totalShots() {
        return totalShots;
    }

    /**
     * Takes a screenshot named {@code playloop-<step>-<nn>-<what>} and logs {@code RPG_PLAYLOOP_SHOT <step> <file>},
     * which the workflow turns into the index and the contact sheet.
     */
    public void shot(String what) {
        connection.waitForClientboundPackets();
        client.waitTicks(2);
        client.runOnClient(c -> c.gui.toastManager().clear());
        String name = "playloop-%s-%02d-%s".formatted(currentStep, ++shotsInStep, what);
        client.takeScreenshot(name);
        totalShots++;
        System.out.println("RPG_PLAYLOOP_SHOT " + currentStep + " " + name + ".png");
    }

    /**
     * World setup that every run needs, whichever steps are selected: fixed daytime and weather, no mob spawning,
     * survival mode, and the gray platform. Runs once before the first step.
     */
    void setUpWorld() {
        command("time set 6000");
        command("gamerule advance_time false");
        command("gamerule spawn_mobs false");
        command("weather clear");
        server.runOnServer(s -> player(s).setGameMode(GameType.SURVIVAL));
        buildPlatform();
        teleportToPlatform(0.0F);
        client.waitTicks(20);
    }

    /**
     * Picks the swordsman for the player without the screen (decision 0017), for runs that leave out the
     * {@code class} step, so the class selection screen does not cover the other steps' screenshots.
     */
    void chooseClassQuietly() {
        command("execute as @a run rpgmod class choose swordsman");
        connection.waitForClientboundPackets();
        client.waitTicks(20);
        client.setScreen(() -> null);
        client.waitTicks(4);
    }

    /** Runs a command on the server as the server itself (permission level 4). */
    public void command(String command) {
        server.runOnServer(s -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), command));
    }

    public static ServerPlayer player(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    /** Teleports the player onto the platform center, facing the given yaw. */
    public void teleportToPlatform(float yaw) {
        server.runOnServer(s -> player(s).teleportTo(s.overworld(), 0.5D, FLOOR_Y + 1, 0.5D,
                Set.<Relative>of(), yaw, 0.0F, true));
        connection.waitForClientboundPackets();
        client.waitTicks(10);
    }

    /**
     * Builds the gray-box test platform at the world origin: smooth stone floor, air above it, and a glowstone
     * post every 8 blocks so movement is visible in screenshots. Experiments build their own areas next to it.
     */
    public void buildPlatform() {
        server.runOnServer(s -> {
            ServerLevel level = s.overworld();
            for (int x = -PLATFORM_RADIUS; x <= PLATFORM_RADIUS; x++) {
                for (int z = -PLATFORM_RADIUS; z <= PLATFORM_RADIUS; z++) {
                    level.setBlockAndUpdate(new BlockPos(x, FLOOR_Y, z), Blocks.SMOOTH_STONE.defaultBlockState());
                    for (int y = FLOOR_Y + 1; y <= FLOOR_Y + 6; y++) {
                        level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                    }
                    boolean post = x % 8 == 0 && z % 8 == 0 && (x != 0 || z != 0);
                    if (post) {
                        level.setBlockAndUpdate(new BlockPos(x, FLOOR_Y + 1, z), Blocks.GLOWSTONE.defaultBlockState());
                        level.setBlockAndUpdate(new BlockPos(x, FLOOR_Y + 2, z), Blocks.GLOWSTONE.defaultBlockState());
                    }
                }
            }
        });
    }
}
