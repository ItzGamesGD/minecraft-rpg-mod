package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.combat.status.StatusScreen;
import dev.itzgamesgd.rpgmod.client.gear.ExchangeScreen;
import dev.itzgamesgd.rpgmod.client.gear.SmithingScreen;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

/** Decision 0051 in a real world: the last steps of a tier, the breakthrough, and changing currencies. Opt-in with {@code -Drpgmod.tierview=true}. */
public final class TierViewClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.tierview")) {
            System.out.println("RPG_TIERVIEW_SKIPPED (set -Drpgmod.tierview=true to run)");
            return;
        }
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "peaceful");
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            run(server, "execute as @a run rpgmod class choose swordsman", "execute as @a run rpgmod smith set 7",
                    "execute as @a run rpgmod smith supply", "execute as @a run rpgmod smith open");
            window(context, "tierview-01-two-materials");
            // The step after this one costs one thing more: the window grows for it.
            run(server, "execute as @a run rpgmod smith set 4", "execute as @a run rpgmod smith supply", "execute as @a run rpgmod smith open");
            context.waitTicks(10);
            ScreenClicks.click(context, "+5 강화");
            window(context, "tierview-01-grown");
            run(server, "execute as @a run rpgmod smith set 10", "execute as @a run rpgmod smith open");
            window(context, "tierview-02-locked");
            server.runOnServer(s -> QuestSkips.to(RpgWorldView.player(s), "spreading_stones", 0));
            run(server, "execute as @a run rpgmod smith set 10", "execute as @a run rpgmod smith supply", "execute as @a run rpgmod smith open");
            window(context, "tierview-03-ready");
            ScreenClicks.click(context, "돌파");
            window(context, "tierview-04-next-tier");
            WeaponState now = server.computeOnServer(s -> GearModule.smithing().state(RpgWorldView.player(s)));
            if (!now.equals(new WeaponState(1, 0, false))) throw new AssertionError("the button should break through, the weapon is " + now);
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            run(server, "rpgmod money give @a gold 12340", "rpgmod money give @a sapphire 215", "rpgmod money give @a crystal 1");
            server.runOnServer(s -> GearModule.exchange().openFromTalk(RpgWorldView.player(s), () -> true));
            context.waitFor(c -> c.gui.screen() instanceof ExchangeScreen);
            context.waitTicks(10);
            context.takeScreenshot("tierview-05-exchange");
            ScreenClicks.click(context, "1,000 → 10");
            context.waitTicks(10);
            context.takeScreenshot("tierview-06-changed");
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            context.waitTicks(10);
            RpgWorldView.shot(context, connection, "tierview-07-purse");
            context.getInput().pressKey(InputConstants.KEY_K);
            context.waitFor(c -> c.gui.screen() instanceof StatusScreen);
            context.waitTicks(5);
            context.takeScreenshot("tierview-08-status");
            System.out.println("RPG_TIERVIEW_COMPLETE");
        }
    }

    private static void window(ClientGameTestContext context, String name) {
        context.waitFor(c -> c.gui.screen() instanceof SmithingScreen);
        context.waitTicks(10);
        context.takeScreenshot(name);
    }

    private static void run(TestDedicatedServerContext server, String... commands) {
        server.runOnServer(s -> {
            for (String command : commands) RpgWorldView.command(s, command);
        });
    }
}
