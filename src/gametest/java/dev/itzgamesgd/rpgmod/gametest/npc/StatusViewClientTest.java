package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.combat.status.StatusHud;
import dev.itzgamesgd.rpgmod.client.combat.status.StatusScreen;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

/**
 * Decisions 0046 and 0048 in a real world: the bars, the level, the purse and the status window, where points are spent. Opt-in with {@code -Drpgmod.statusview=true}.
 */
public final class StatusViewClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.statusview")) {
            System.out.println("RPG_STATUSVIEW_SKIPPED (set -Drpgmod.statusview=true to run)");
            return;
        }
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "peaceful");
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(6));
            context.waitTicks(30);
            if (context.computeOnClient(c -> StatusHud.INSTANCE.shown().isPresent())) throw new AssertionError("a line before there is a class");
            RpgWorldView.shot(context, connection, "statusview-01-no-class");
            run(server, "execute as @a run rpgmod class choose swordsman");
            run(server, "execute as @a run gamerule natural_health_regeneration false");
            run(server, "damage @p 13 minecraft:generic");
            server.runOnServer(s -> PlayerProfiles.of(s).update(RpgWorldView.player(s).getUUID(), p -> p.withMoney("gold", 1350)));
            run(server, "execute as @a run rpgmod smith supply", "execute as @a run rpgmod smith set 4");
            run(server, "execute as @a run rpgmod mana 35");
            context.waitTicks(12);
            context.takeScreenshot("statusview-02-hurt");
            run(server, "effect give @p minecraft:absorption 60 3", "effect give @p minecraft:poison 60 0");
            context.waitTicks(20);
            context.takeScreenshot("statusview-03-poison-absorption");
            run(server, "effect clear @p");

            open(context);
            int armor = context.computeOnClient(c -> c.player.getArmorValue());
            if (armor != 3) throw new AssertionError("the leather chestplate should count for 3, got " + armor);
            context.takeScreenshot("statusview-04-window");
            // It follows what happens while it is open.
            run(server, "rpgmod moves unlock @p", "execute as @a run rpgmod mana 80");
            context.waitTicks(20);
            context.takeScreenshot("statusview-05-window-later");

            ScreenClicks.click(context, "스탯");
            context.takeScreenshot("statusview-06-stats-none");
            run(server, "rpgmod level give @p 100");
            context.waitTicks(20);
            context.takeScreenshot("statusview-07-level-up");
            ScreenClicks.click(context, "+");
            ScreenClicks.click(context, "+");
            context.waitFor(c -> StatusHud.INSTANCE.shown().orElseThrow().points() == 6);
            context.waitTicks(80);
            context.takeScreenshot("statusview-08-spent");
            ScreenClicks.click(context, "상태");
            context.takeScreenshot("statusview-09-status-page");
            context.getInput().pressKey(InputConstants.KEY_K);
            context.waitTicks(3);
            if (context.computeOnClient(c -> c.gui.screen() != null)) throw new AssertionError("the same key should close the window");

            context.runOnClient(c -> c.gui.hud.getChat().clearMessages(false));
            run(server, "rpgmod level give @p 200");
            context.waitTicks(20);
            context.takeScreenshot("statusview-10-hud");
            // Materials are not items any more: whatever lies in a slot goes into the pouch.
            server.runOnServer(s -> {
                Materials.add(RpgWorldView.player(s), "steel", 12340);
                RpgWorldView.player(s).getInventory().add(Materials.stack("iron_scrap", 40));
            });
            context.waitTicks(40);
            context.getInput().pressKey(InputConstants.KEY_E);
            context.waitFor(c -> c.gui.screen() instanceof InventoryScreen);
            context.waitTicks(5);
            context.takeScreenshot("statusview-10b-inventory");
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            context.waitFor(c -> c.gui.screen() == null);
            run(server, "gamemode creative @p");
            context.waitTicks(10);
            context.takeScreenshot("statusview-11-creative");
            System.out.println("RPG_STATUSVIEW_COMPLETE");
        }
    }

    private static void open(ClientGameTestContext context) {
        context.getInput().pressKey(InputConstants.KEY_K);
        context.waitFor(c -> c.gui.screen() instanceof StatusScreen);
        context.waitTicks(3);
    }

    private static void run(TestDedicatedServerContext server, String... commands) {
        server.runOnServer(s -> {
            for (String command : commands) RpgWorldView.command(s, command);
        });
    }
}
