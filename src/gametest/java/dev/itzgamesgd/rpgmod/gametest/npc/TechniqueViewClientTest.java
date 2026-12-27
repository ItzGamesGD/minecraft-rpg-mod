package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.world.entity.monster.Monster;

/** Decision 0073 with real clicks: the window that promises a technique, then all three of them. Opt-in with {@code -Drpgmod.techniqueview=true}. */
public final class TechniqueViewClientTest implements FabricClientGameTest {
    private ClientGameTestContext context;
    private TestDedicatedServerContext server;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.techniqueview")) {
            System.out.println("RPG_TECHNIQUEVIEW_SKIPPED (set -Drpgmod.techniqueview=true to run)");
            return;
        }
        this.context = context;
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext started = RpgWorldView.create(context, "normal"); TestDedicatedServerConnection connection = started.connect()) {
            server = started;
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(6));
            run("time set 6000", "execute as @a run rpgmod class choose swordsman", "execute at @p run fill ~-8 ~ ~-3 ~8 ~5 ~16 minecraft:air",
                    "execute at @p run fill ~-8 ~-1 ~-3 ~8 ~-1 ~16 minecraft:grass_block", "execute as @p at @s run tp @s ~ ~ ~ 0 8");
            level(2);
            RpgWorldView.shot(context, connection, "techniqueview-01-start");
            run("execute as @a run rpgmod smith supply");
            server.runOnServer(s -> GearModule.smithingWindow().open(RpgWorldView.player(s)));
            context.waitTicks(10);
            context.takeScreenshot("techniqueview-02-window");
            ScreenClicks.click(context, "+3 강화");
            context.waitTicks(10);
            context.setScreen(() -> null);
            context.waitTicks(25);
            context.takeScreenshot("techniqueview-03-learned");

            goblins(0, 2.6, 2.6, 1.6, -2.6, 1.6, 0, 9);
            strikes("slash");
            hurt("the wide slash", 3);
            level(6);
            // It only flies if the blow itself meets somebody.
            goblins(0, 2.6, 0, 6, 1.1, 8, -1.1, 9);
            strikes("wave");
            hurt("the wave", 4);
            level(10);
            run("kill @e[type=rpgmod:mossear_goblin]", "execute at @p run summon rpgmod:oliveear_goblin ~ ~ ~2.8 {NoAI:1b,Rotation:[180f,0f],attributes:[{id:\"minecraft:max_health\",base:1000}],Health:100f}");
            context.waitTicks(30);
            click();
            for (int i = 1; i <= 5; i++) {
                context.waitTicks(1);
                context.takeScreenshot("techniqueview-06-last-blow-" + i);
            }
            float left = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(Monster.class, RpgWorldView.player(s).getBoundingBox().inflate(12), m -> true).getFirst().getHealth());
            System.out.println("RPG_TECHNIQUEVIEW the last blow left " + left + " of 100");
            if (left > 50) throw new AssertionError("the last blow should be three times as hard, left " + left);
            System.out.println("RPG_TECHNIQUEVIEW_COMPLETE");
        }
    }

    /** Two into the air and the third, watched. */
    private void strikes(String what) {
        context.waitTicks(70);
        for (int i = 0; i < 2; i++) {
            click();
            context.waitTicks(15);
        }
        click();
        for (int i = 1; i <= 6; i++) {
            context.waitTicks(i == 1 ? 2 : 1);
            context.takeScreenshot("techniqueview-0" + (what.equals("slash") ? 4 : 5) + "-" + what + "-" + i);
        }
        context.waitTicks(15);
    }

    private void click() {
        context.getInput().pressKey(options -> options.keyAttack);
    }

    private void hurt(String by, int least) {
        long hurt = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(Monster.class, RpgWorldView.player(s).getBoundingBox().inflate(14), m -> true).stream()
                .filter(m -> m.getHealth() < m.getMaxHealth()).count());
        long there = server.computeOnServer(s -> (long) s.overworld().getEntitiesOfClass(Monster.class, RpgWorldView.player(s).getBoundingBox().inflate(14), m -> true).size());
        System.out.println("RPG_TECHNIQUEVIEW " + by + ": " + hurt + " hurt of " + there + " still there");
        if (hurt < least) throw new AssertionError(by + " should have hurt " + least + ", hurt " + hurt);
    }

    private void level(int level) {
        server.runOnServer(s -> GearModule.smithing().set(RpgWorldView.player(s), new WeaponState(level, false)));
    }

    /** Standing still and hard to kill, at these places beside and ahead of the player. */
    private void goblins(double... places) {
        run("kill @e[type=rpgmod:mossear_goblin]");
        for (int i = 0; i < places.length; i += 2) {
            run("execute at @p run summon rpgmod:mossear_goblin ~" + places[i] + " ~ ~" + places[i + 1]
                    + " {NoAI:1b,Rotation:[180f,0f],attributes:[{id:\"minecraft:max_health\",base:200}],Health:200f}");
        }
    }

    private void run(String... commands) {
        server.runOnServer(s -> {
            for (String command : commands) RpgWorldView.command(s, command);
        });
    }
}
