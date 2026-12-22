package dev.itzgamesgd.rpgmod.gametest.playloop;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

/**
 * Whole play loop with screenshots (decision 0009): a real client joins a dedicated server, runs every
 * {@link PlayLoopSteps} step in order and leaves the world. Opt-in with {@code -Drpgmod.playloop=true}; pick steps
 * with {@code -Drpgmod.playloop.steps=join,walk} (default {@code all}). Log markers, one per line:
 * {@code RPG_PLAYLOOP_STEP_START <id> <description>}, {@code RPG_PLAYLOOP_SHOT <id> <file>},
 * {@code RPG_PLAYLOOP_STEP_OK <id> <ms>}, {@code RPG_PLAYLOOP_COMPLETE steps=<n> shots=<n>}. Adapted from
 * MoreMinecrafts' ReleaseEyesClientCapture. It records what the client shows; a person judges it.
 */
public final class PlayLoopClientCapture implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.playloop")) {
            System.out.println("RPG_PLAYLOOP_SKIPPED (set -Drpgmod.playloop=true to run)");
            return;
        }
        List<PlayLoopStep> steps = selectedSteps(System.getProperty("rpgmod.playloop.steps", "all"));
        Properties properties = new Properties();
        properties.setProperty("online-mode", "false");
        properties.setProperty("difficulty", "peaceful");
        properties.setProperty("spawn-monsters", "false");
        try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties);
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            connection.waitForClientboundPackets();
            context.waitTicks(20);
            PlayLoop loop = new PlayLoop(context, server, connection);
            loop.setUpWorld();
            System.out.println("RPG_PLAYLOOP_WORLD_READY");
            for (PlayLoopStep step : steps) {
                System.out.println("RPG_PLAYLOOP_STEP_START " + step.id() + " " + step.description());
                long started = System.nanoTime();
                loop.beginStep(step.id());
                step.run(loop);
                System.out.println("RPG_PLAYLOOP_STEP_OK " + step.id() + " " + (System.nanoTime() - started) / 1_000_000L);
            }
            System.out.println("RPG_PLAYLOOP_COMPLETE steps=" + steps.size() + " shots=" + loop.totalShots());
        }
        System.out.println("RPG_PLAYLOOP_LEFT_WORLD");
    }

    static List<PlayLoopStep> selectedSteps(String filter) {
        List<PlayLoopStep> all = PlayLoopSteps.all();
        if (filter == null || filter.isBlank() || filter.trim().equals("all")) return all;
        Set<String> wanted = new LinkedHashSet<>(Arrays.stream(filter.split(",")).map(String::trim)
                .filter(s -> !s.isEmpty()).toList());
        List<PlayLoopStep> selected = new ArrayList<>();
        for (PlayLoopStep step : all) {
            if (wanted.remove(step.id())) selected.add(step);
        }
        if (!wanted.isEmpty()) {
            throw new AssertionError("unknown play loop steps " + wanted + "; known: "
                    + all.stream().map(PlayLoopStep::id).toList());
        }
        return selected;
    }
}
