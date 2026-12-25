package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.client.npc.DialogueScreen;
import dev.itzgamesgd.rpgmod.client.quest.ObjectiveHud;
import dev.itzgamesgd.rpgmod.client.quest.RequestScreen;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.world.level.GameType;

/**
 * Decision 0054, as a player sees it: the clerk, the board, the way to the goblins, and the report. Runs only with
 * {@code -Drpgmod.requestview=true}.
 */
public final class RequestViewClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.requestview")) {
            System.out.println("RPG_REQUESTVIEW_SKIPPED (set -Drpgmod.requestview=true to run)");
            return;
        }
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "peaceful");
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            PlaceLookup.Anchor town = server.computeOnServer(s -> {
                RpgWorldView.command(s, "execute as @a run rpgmod class choose swordsman");
                QuestSkips.to(RpgWorldView.player(s), "guild_start", 0);
                RpgWorldView.command(s, "rpgmod unlock give @a bandit_chief_down");
                RpgWorldView.player(s).setGameMode(GameType.CREATIVE);
                return new RpgWorld().anchor(s, "plains_town").orElseThrow();
            });
            RpgWorldView.go(context, server, connection, town.column(-15, 25), town.yaw(90));
            context.waitTicks(80);
            RpgWorldView.shot(context, connection, "requestview-01-guild");
            talk(context, server, connection, town);
            context.takeScreenshot("requestview-02-talk");
            ScreenClicks.click(context, "의뢰를 볼게요");
            context.waitFor(c -> c.gui.screen() instanceof RequestScreen);
            context.waitTicks(5);
            context.takeScreenshot("requestview-03-board");
            ScreenClicks.click(context, "받기");
            context.waitFor(c -> c.gui.screen() == null);
            context.waitFor(c -> ObjectiveHud.INSTANCE.shown().filter(view -> view.request() && view.waiting().isPresent()).isPresent());
            context.waitTicks(5);
            context.takeScreenshot("requestview-04-taken");

            server.runOnServer(s -> RpgWorldView.command(s, "rpgmod request finish @a"));
            talk(context, server, connection, town);
            context.takeScreenshot("requestview-05-ready");
            ScreenClicks.click(context, "의뢰를 볼게요");
            context.waitFor(c -> c.gui.screen() instanceof RequestScreen);
            context.waitTicks(5);
            context.takeScreenshot("requestview-06-report");
            ScreenClicks.click(context, "보고");
            context.waitTicks(30);
            context.takeScreenshot("requestview-07-paid");
            int done = server.computeOnServer(s -> QuestModule.quests().requests().view(RpgWorldView.player(s)).done());
            if (done != 1) throw new AssertionError(done + " requests are done");
            context.setScreen(() -> null);
            context.waitFor(c -> ObjectiveHud.INSTANCE.shown().filter(view -> !view.request()).isPresent());
            System.out.println("RPG_REQUESTVIEW_COMPLETE");
        }
    }

    private static void talk(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection, PlaceLookup.Anchor town) {
        RpgWorldView.go(context, server, connection, town.column(-23, 24), town.yaw(90));
        context.waitTicks(20);
        context.getInput().pressKey(options -> options.keyUse);
        context.waitFor(c -> c.gui.screen() instanceof DialogueScreen);
        context.waitTicks(40);
    }
}
