package dev.itzgamesgd.rpgmod.gametest.playloop;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

/**
 * Whole play loop with screenshots (decision 0009): a real client joins a dedicated server, runs every
 * {@link PlayLoopSteps} step in order and leaves the world. Opt-in with {@code -Drpgmod.playloop=true}; pick steps
 * with {@code -Drpgmod.playloop.steps=join,walk} (default {@code all}) and the language with
 * {@code -Drpgmod.playloop.lang=en_us} (default {@code ko_kr}). Log markers, one per line:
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
        useLanguage(context, System.getProperty("rpgmod.playloop.lang", "ko_kr"));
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
            if (steps.stream().noneMatch(step -> step.id().equals("class"))) loop.chooseClassQuietly();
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

    /** Shows the game in the given language (Korean by default), so the screenshots read as players see them. */
    private static void useLanguage(ClientGameTestContext context, String code) {
        CompletableFuture<Void> reload = context.computeOnClient(c -> {
            if (c.options.languageCode.equals(code)) return CompletableFuture.<Void>completedFuture(null);
            c.options.languageCode = code;
            c.getLanguageManager().setSelected(code);
            return c.reloadResourcePacks();
        });
        for (int i = 0; i < 1200 && !reload.isDone(); i++) context.waitTick();
        if (!reload.isDone()) throw new AssertionError("switching the language to " + code + " did not finish");
        context.waitTicks(20);
        System.out.println("RPG_PLAYLOOP_LANGUAGE " + code);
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
