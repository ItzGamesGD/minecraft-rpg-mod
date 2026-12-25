package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.combat.status.StatusScreen;
import dev.itzgamesgd.rpgmod.client.gear.RuneScreen;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

/** Decision 0050 in a real world: the rune window from empty to merged, and the skills of every rune. Opt-in with {@code -Drpgmod.runeview=true}. */
public final class RuneViewClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.runeview")) {
            System.out.println("RPG_RUNEVIEW_SKIPPED (set -Drpgmod.runeview=true to run)");
            return;
        }
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "normal");
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(6));
            run(server, "execute as @a run rpgmod class choose swordsman", "rpgmod level set @a 5", "execute as @a run rpgmod smith set 0 2",
                    "execute at @p run fill ~-8 ~ ~-3 ~8 ~5 ~20 minecraft:air", "execute at @p run fill ~-8 ~-1 ~-3 ~8 ~-1 ~20 minecraft:grass_block",
                    "execute as @p at @s run tp @s ~ ~ ~ 0 12");
            runes(context);
            context.takeScreenshot("runeview-01-empty");
            run(server, "rpgmod rune give @a fire_1", "rpgmod rune give @a fire_1", "rpgmod rune give @a lightning_1", "rpgmod rune give @a lightning_2");
            ScreenClicks.click(context, "상태");
            context.waitFor(c -> c.gui.screen() instanceof StatusScreen);
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            context.waitTicks(10);
            RpgWorldView.shot(context, connection, "runeview-02-found");
            runes(context);
            ScreenClicks.click(context, "장착");
            context.waitTicks(10);
            context.takeScreenshot("runeview-03-worn");
            ScreenClicks.click(context, "합성");
            context.waitTicks(5);
            context.takeScreenshot("runeview-04-sure");
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            context.waitTicks(5);
            for (String rune : new String[] {"fire_1", "fire_2", "lightning_1", "lightning_2"}) {
                run(server, "rpgmod rune clear @a", "rpgmod rune give @a " + rune, "rpgmod skills reset @a", "execute as @a run rpgmod mana 200",
                        "kill @e[type=rpgmod:mossear_goblin]", "kill @e[type=item]", "execute as @p at @s align xz run tp @s ~0.5 ~ ~0.5 0 12");
                for (double[] at : new double[][] {{0, 3}, {2, 3.5}, {-2, 3.5}, {1, 8}, {-3, 11}, {3, 13}}) {
                    run(server, "execute at @p run summon rpgmod:mossear_goblin ~" + at[0] + " ~ ~" + at[1] + " {NoAI:1b,Rotation:[180f,0f],Health:20f}");
                }
                // Long enough for the fight before to be over.
                context.waitTicks(110);
                runes(context);
                ScreenClicks.click(context, "장착");
                context.waitTicks(5);
                context.getInput().pressKey(InputConstants.KEY_ESCAPE);
                context.waitTicks(20);
                context.getInput().pressKey(InputConstants.KEY_X);
                context.waitTicks(rune.endsWith("2") ? 8 : 7);
                context.takeScreenshot("runeview-05-" + rune + "-area");
                context.waitTicks(16);
                context.getInput().pressKey(InputConstants.KEY_Z);
                context.waitTicks(4);
                context.takeScreenshot("runeview-06-" + rune + "-dash");
                context.waitTicks(15);
                run(server, "execute as @p at @s run tp @s ~ ~ ~-10");
            }
            System.out.println("RPG_RUNEVIEW_COMPLETE");
        }
    }

    /** By the way a player goes: the status window, then its last button. */
    private static void runes(ClientGameTestContext context) {
        context.getInput().pressKey(InputConstants.KEY_K);
        context.waitFor(c -> c.gui.screen() instanceof StatusScreen);
        ScreenClicks.click(context, "룬");
        context.waitFor(c -> c.gui.screen() instanceof RuneScreen);
        context.waitTicks(5);
    }

    private static void run(TestDedicatedServerContext server, String... commands) {
        server.runOnServer(s -> {
            for (String command : commands) RpgWorldView.command(s, command);
        });
    }
}
