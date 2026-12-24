package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.combat.skill.SkillHud;
import dev.itzgamesgd.rpgmod.client.combat.status.StatusScreen;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.world.phys.Vec3;

/** Decision 0049 in a real world: both skills with their keys, how far the dash goes, and their page. Opt-in with {@code -Drpgmod.skillview=true}. */
public final class SkillViewClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.skillview")) {
            System.out.println("RPG_SKILLVIEW_SKIPPED (set -Drpgmod.skillview=true to run)");
            return;
        }
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "normal");
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(6));
            run(server, "execute as @a run rpgmod class choose swordsman", "execute at @p run fill ~-6 ~ ~-3 ~6 ~4 ~12 minecraft:air",
                    "execute at @p run fill ~-6 ~-1 ~-3 ~6 ~-1 ~12 minecraft:grass_block", "execute as @p at @s run tp @s ~ ~ ~ 0 12");
            RpgWorldView.shot(context, connection, "skillview-01-level-1");
            // One step a block high in the way of the dash.
            run(server, "execute at @p run fill ~-6 ~ ~4 ~6 ~ ~12 minecraft:grass_block", "rpgmod level give @p 100");
            goblins(server, 0, 3, 1.5, 6, -1.5, 7);
            context.waitTicks(20);
            Vec3 from = context.computeOnClient(c -> c.player.position());
            context.getInput().pressKey(InputConstants.KEY_Z);
            context.waitTicks(4);
            context.takeScreenshot("skillview-02-dash");
            context.waitTicks(16);
            Vec3 to = context.computeOnClient(c -> c.player.position());
            System.out.println("RPG_SKILLVIEW_DASH from " + from + " to " + to);
            if (to.z - from.z < 5 || to.z - from.z > 7.5 || to.y - from.y != 1) throw new AssertionError("6 ahead and one step up, went from " + from + " to " + to);
            context.takeScreenshot("skillview-03-after-dash");

            run(server, "kill @e[type=rpgmod:mossear_goblin]");
            goblins(server, 2, 2, -2, 2, 0, 3);
            run(server, "execute as @a run rpgmod mana 110");
            context.waitTicks(30);
            context.getInput().pressKey(InputConstants.KEY_X);
            for (int i = 1; i <= 3; i++) {
                context.waitTicks(i == 1 ? 6 : 2);
                context.takeScreenshot("skillview-04-area-" + i);
            }
            context.waitTicks(60);
            context.getInput().pressKey(InputConstants.KEY_X);
            run(server, "execute as @a run rpgmod mana 10");
            context.waitTicks(100);
            run(server, "execute as @a run rpgmod mana 10");
            context.waitTicks(8);
            context.takeScreenshot("skillview-05-no-mana");
            int slots = context.computeOnClient(c -> SkillHud.INSTANCE.shown().orElseThrow().slots().size());
            if (slots != 2) throw new AssertionError("two skills beside the hotbar, not " + slots);

            context.getInput().pressKey(InputConstants.KEY_K);
            context.waitFor(c -> c.gui.screen() instanceof StatusScreen);
            ScreenClicks.click(context, "스킬");
            ScreenClicks.click(context, "+");
            context.waitTicks(10);
            context.takeScreenshot("skillview-06-page");
            System.out.println("RPG_SKILLVIEW_COMPLETE");
        }
    }

    /** Standing still, at these places beside and ahead of the player. */
    private static void goblins(TestDedicatedServerContext server, double... places) {
        for (int i = 0; i < places.length; i += 2) {
            run(server, "execute at @p run summon rpgmod:mossear_goblin ~" + places[i] + " ~ ~" + places[i + 1] + " {NoAI:1b,Rotation:[180f,0f]}");
        }
    }

    private static void run(TestDedicatedServerContext server, String... commands) {
        server.runOnServer(s -> {
            for (String command : commands) RpgWorldView.command(s, command);
        });
    }
}
