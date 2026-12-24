package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.combat.status.StatusHud;
import dev.itzgamesgd.rpgmod.client.combat.status.StatusScreen;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

/**
 * Decision 0046 in a real world: the bars, the purse and the status window. Opt-in with {@code -Drpgmod.statusview=true}.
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
            server.runOnServer(s -> PlayerProfiles.of(s).update(RpgWorldView.player(s).getUUID(), p -> p.withMoney(1350)));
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
            context.getInput().pressKey(InputConstants.KEY_K);
            context.waitTicks(3);
            if (context.computeOnClient(c -> c.gui.screen() != null)) throw new AssertionError("the same key should close the window");

            run(server, "gamemode creative @p");
            context.waitTicks(10);
            context.takeScreenshot("statusview-06-creative");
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
