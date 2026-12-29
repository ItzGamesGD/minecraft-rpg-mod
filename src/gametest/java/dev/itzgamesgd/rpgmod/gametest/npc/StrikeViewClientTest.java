package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.combat.fight.FightLooks;
import dev.itzgamesgd.rpgmod.combat.skill.Techniques;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.rune.Runes;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.CameraType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/** Decision 0087 in a real world: what every blow and both skills look like without a rune and with each. Opt-in with {@code -Drpgmod.strikeview=true}. */
public final class StrikeViewClientTest implements FabricClientGameTest {
    private ClientGameTestContext context;
    private TestDedicatedServerContext server;
    private int shot = 1;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.strikeview")) {
            System.out.println("RPG_STRIKEVIEW_SKIPPED (set -Drpgmod.strikeview=true to run)");
            return;
        }
        this.context = context;
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext started = RpgWorldView.create(context, "normal"); TestDedicatedServerConnection connection = started.connect()) {
            server = started;
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(6));
            run("execute as @a run rpgmod class choose swordsman", "time set 6000", "weather clear", "execute at @p run fill ~-9 ~ ~-9 ~9 ~6 ~14 minecraft:air",
                    "execute at @p run fill ~-9 ~-1 ~-9 ~9 ~-1 ~14 minecraft:grass_block", "execute as @p at @s run tp @s ~ ~ ~ 0 8", "rpgmod level give @p 3000", "execute as @a run rpgmod smith set 10 2");
            RpgWorldView.shot(context, connection, "strikeview-00-start");
            List<Double> home = server.computeOnServer(s -> List.of(player(s).getX(), player(s).getY(), player(s).getZ()));
            for (String rune : new String[] {"", "fire_1", "fire_2", "lightning_1", "lightning_2"}) {
                String name = rune.isEmpty() ? "none" : rune;
                if (!rune.isEmpty()) {
                    server.runOnServer(s -> {
                        GearModule.runes().give(player(s), rune);
                        if (GearModule.runes().wear(player(s), rune) != Runes.Outcome.DONE) throw new AssertionError("cannot wear " + rune);
                    });
                }
                for (CameraType camera : rune.endsWith("_1") ? List.of(CameraType.FIRST_PERSON) : List.of(CameraType.FIRST_PERSON, CameraType.THIRD_PERSON_BACK)) {
                    context.runOnClient(c -> c.options.setCameraType(camera));
                    String how = name + (camera == CameraType.FIRST_PERSON ? "" : "-behind");
                    boolean both = camera == CameraType.FIRST_PERSON;
                    if (!rune.endsWith("_1")) {
                        for (int strike = 1; strike <= 3; strike++) {
                            server.runOnServer(s -> Techniques.current().struck(player(s)));
                            context.waitTicks(3);
                            if (strike != 1) picture(how + "-strike-" + strike);
                            context.waitTicks(strike == 3 ? 20 : 6);
                        }
                        if (both) for (String blow : new String[] {"counter", "finisher"}) {
                            goblins(0, 2.6);
                            server.runOnServer(s -> FightLooks.met(player(s), player(s).level().getEntitiesOfClass(Mob.class, player(s).getBoundingBox().inflate(6), LivingEntity::isAlive).getFirst(),
                                    blow.equals("counter") ? RpgSounds.HIT_HEAVY : RpgSounds.FINISHER, blow));
                            context.waitTicks(3);
                            picture(how + "-" + blow);
                            context.waitTicks(10);
                            run("kill @e[type=rpgmod:mossear_goblin]");
                        }
                    }
                    for (int key : new int[] {InputConstants.KEY_Z, InputConstants.KEY_X}) {
                        run("execute as @a run rpgmod mana 1000");
                        context.waitTicks(4);
                        context.getInput().pressKey(key);
                        context.waitTicks(key == InputConstants.KEY_Z ? 6 : 8);
                        picture(how + (key == InputConstants.KEY_Z ? "-dash" : "-area"));
                        context.waitTicks(2);
                        picture(how + (key == InputConstants.KEY_Z ? "-dash" : "-area") + "-later");
                        context.waitTicks(200);
                        run("tp @p " + home.get(0) + " " + home.get(1) + " " + home.get(2) + " 0 8");
                        context.waitTicks(5);
                    }
                }
            }
            System.out.println("RPG_STRIKEVIEW_COMPLETE");
        }
    }

    private static ServerPlayer player(MinecraftServer s) {
        return RpgWorldView.player(s);
    }

    private void picture(String what) {
        context.runOnClient(c -> c.gui.toastManager().clear());
        context.takeScreenshot("strikeview-%02d-%s".formatted(shot++, what));
    }

    private void goblins(double x, double z) {
        run("execute at @p run summon rpgmod:mossear_goblin ~" + x + " ~ ~" + z + " {NoAI:1b,Rotation:[180f,0f]}");
        context.waitTicks(4);
    }

    private void run(String... commands) {
        server.runOnServer(s -> {
            for (String command : commands) RpgWorldView.command(s, command);
        });
    }
}
