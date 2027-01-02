package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.combat.status.StatusScreen;
import dev.itzgamesgd.rpgmod.client.gear.RuneEquipScreen;
import dev.itzgamesgd.rpgmod.client.gear.RuneScreen;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.gametest.ui.SkillInputs;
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
            run(server, "execute as @a run rpgmod class choose swordsman", "rpgmod unlock give @a first_skill", "rpgmod level set @a 5", "execute as @a run rpgmod smith set 0 2",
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
            // Only with the weapon in the hand (decision 0076).
            context.getInput().pressKey(InputConstants.KEY_2);
            context.waitTicks(5);
            context.getInput().pressKey(InputConstants.KEY_G);
            context.waitTicks(10);
            if (context.computeOnClient(c -> c.gui.screen() != null)) throw new AssertionError("without the weapon in the hand no window should open");
            context.takeScreenshot("runeview-02-not-held");
            context.getInput().pressKey(InputConstants.KEY_1);
            context.waitTicks(5);
            equipping(context);
            ScreenClicks.rune(context, "fire_1");
            context.waitTicks(5);
            context.takeScreenshot("runeview-03-before");
            ScreenClicks.click(context, "장착");
            // It makes room for the light that goes into the blade (decision 0104).
            context.waitFor(c -> c.gui.screen() == null);
            context.waitTicks(20);
            context.takeScreenshot("runeview-03-worn");
            equipping(context);
            // The key that opened it closes it.
            context.getInput().pressKey(InputConstants.KEY_G);
            context.waitTicks(5);
            if (context.computeOnClient(c -> c.gui.screen() != null)) throw new AssertionError("the key should close the window again");
            runes(context);
            context.takeScreenshot("runeview-04-storage");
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
                equipping(context);
                ScreenClicks.click(context, "장착");
                context.waitFor(c -> c.gui.screen() == null);
                context.waitTicks(40);
                SkillInputs.press(context, 1);
                context.waitTicks(rune.endsWith("2") ? 8 : 7);
                context.takeScreenshot("runeview-05-" + rune + "-ahead");
                context.waitTicks(16);
                SkillInputs.press(context, 0);
                context.waitTicks(4);
                context.takeScreenshot("runeview-06-" + rune + "-one");
                context.waitTicks(25);
                SkillInputs.press(context, 2);
                context.waitTicks(12);
                context.takeScreenshot("runeview-07-" + rune + "-around");
                context.waitTicks(15);
                run(server, "execute as @p at @s run tp @s ~ ~ ~-10");
            }
            System.out.println("RPG_RUNEVIEW_COMPLETE");
        }
    }

    private static void equipping(ClientGameTestContext context) {
        context.getInput().pressKey(InputConstants.KEY_G);
        context.waitFor(c -> c.gui.screen() instanceof RuneEquipScreen);
        context.waitTicks(5);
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
