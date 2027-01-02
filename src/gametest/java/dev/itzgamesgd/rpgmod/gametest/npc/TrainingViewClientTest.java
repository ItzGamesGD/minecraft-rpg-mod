package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.client.npc.DialogueScreen;
import dev.itzgamesgd.rpgmod.client.zone.TrainingScreen;
import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.combat.moves.CombatMoves;
import dev.itzgamesgd.rpgmod.combat.moves.MovePress;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.event.MobKilled;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.gametest.ui.SkillInputs;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import dev.itzgamesgd.rpgmod.zone.ZoneModule;
import dev.itzgamesgd.rpgmod.zone.training.Training;
import dev.itzgamesgd.rpgmod.zone.training.TrainingRun;
import dev.itzgamesgd.rpgmod.zone.training.Trainings;
import java.util.Set;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Decision 0063, as a player sees it: the straw men and their numbers, the knight and his window, the trial and the hold.
 * Runs only with {@code -Drpgmod.trainingview=true}.
 */
public final class TrainingViewClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.trainingview")) {
            System.out.println("RPG_TRAININGVIEW_SKIPPED (set -Drpgmod.trainingview=true to run)");
            return;
        }
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "normal");
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(6));
            PlaceLookup.Anchor city = server.computeOnServer(s -> {
                RpgWorldView.command(s, "time set 6000");
                RpgWorldView.command(s, "execute as @a run rpgmod class choose swordsman");
                RpgWorldView.command(s, "rpgmod level set @p 5");
                for (int i = 0; i < 5; i++) RpgWorldView.command(s, "rpgmod quest skip @p");
                return new RpgWorld().anchor(s, "plains_town").orElseThrow();
            });
            // ---- the straw men
            RpgWorldView.go(context, server, connection, city.column(-35, -12), city.yaw(180));
            context.waitTicks(60);
            RpgWorldView.shot(context, connection, "trainingview-01-straw-man");
            for (int i = 0; i < 3; i++) {
                context.getInput().pressKey(options -> options.keyAttack);
                context.waitTicks(i == 2 ? 3 : 14);
            }
            context.takeScreenshot("trainingview-02-numbers");
            context.waitTicks(20);
            server.runOnServer(s -> RpgWorldView.command(s, "execute as @p at @s run tp @s ~ ~ ~ ~ 0"));
            SkillInputs.press(context, 0);
            context.waitTicks(9);
            context.takeScreenshot("trainingview-03-skill");
            // ---- the knight
            RpgWorldView.go(context, server, connection, city.column(-33, -2), city.yaw(180));
            context.waitTicks(60);
            context.getInput().pressKey(options -> options.keyUse);
            context.waitFor(c -> c.gui.screen() instanceof DialogueScreen);
            context.waitTicks(10);
            context.takeScreenshot("trainingview-04-talk");
            ScreenClicks.click(context, "훈련을 받고 싶어요.");
            context.waitFor(c -> c.gui.screen() instanceof TrainingScreen);
            context.waitTicks(5);
            context.takeScreenshot("trainingview-05-window-closed");
            context.runOnClient(c -> c.gui.screen().onClose());
            server.runOnServer(s -> {
                RpgWorldView.command(s, "rpgmod moves unlock @p");
                ServerPlayer player = RpgWorldView.player(s);
                for (int i = 0; i < 5; i++) {
                    var goblin = Goblins.type(Goblin.Kind.MOSSEAR)
                            .create(player.level(), EntitySpawnReason.COMMAND);
                    RpgEvents.post(new MobKilled(player, goblin));
                }
            });
            context.waitTicks(80);
            window(context);
            context.takeScreenshot("trainingview-06-window-open");
            // ---- the trial
            start(context, 0);
            inside(context);
            context.waitTicks(40);
            context.takeScreenshot("trainingview-07-room");
            until(context, server, run -> run.running());
            context.waitTicks(3);
            context.takeScreenshot("trainingview-08-go");
            until(context, server, run -> knight(run).attackTicks() >= 8);
            context.takeScreenshot("trainingview-09-blow");
            until(context, server, run -> run.hits() == 1);
            context.takeScreenshot("trainingview-10-hit");
            // Answers the rest as a player with good eyes would.
            for (int i = 0; i < 1600 && server.computeOnServer(s -> !run(s).over()); i++) {
                server.runOnServer(s -> {
                    TrainingRun run = run(s);
                    if (run.over()) return;
                    Boss knight = knight(run);
                    if (knight.attackTicks() >= 0 && knight.action().strikes().contains(knight.attackTicks() + 2)) {
                        CombatMoves.current().press(RpgWorldView.player(s),
                                new MovePress(!knight.action().animation().equals("smash"), 0, 0));
                    }
                });
                context.waitTick();
            }
            context.waitTicks(12);
            context.takeScreenshot("trainingview-11-passed");
            context.waitFor(c -> c.level.dimension() != Trainings.DIMENSION, RpgWorldView.CHUNK_TIMEOUT);
            RpgWorldView.shot(context, connection, "trainingview-12-back");
            // ---- once more, and out again at once: it can be entered as often as one likes (decision 0064)
            window(context);
            context.takeScreenshot("trainingview-12b-window-again");
            start(context, 0);
            inside(context);
            context.waitTicks(20);
            server.runOnServer(s -> ZoneModule.trainings().leave(RpgWorldView.player(s)));
            context.waitFor(c -> c.level.dimension() != Trainings.DIMENSION, RpgWorldView.CHUNK_TIMEOUT);
            context.waitTicks(20);
            // ---- the hold
            window(context);
            start(context, 1);
            inside(context);
            until(context, server, run -> run.running() && run.mobs().size() >= 2);
            context.waitTicks(25);
            context.takeScreenshot("trainingview-13-hold");
            for (int n = 0; n < 16; n++) {
                server.runOnServer(s -> run(s).mobs().stream().filter(Mob::isAlive).findFirst()
                        .ifPresent(mob -> mob.hurtServer(RpgWorldView.player(s).level(), s.overworld().damageSources().playerAttack(RpgWorldView.player(s)), 1000)));
                server.runOnServer(s -> RpgWorldView.player(s).setHealth(20));
                context.waitTicks(25);
            }
            context.takeScreenshot("trainingview-14-hold-later");
            server.runOnServer(s -> {
                ServerPlayer player = RpgWorldView.player(s);
                BlockPos at = run(s).at(new Training.Spot(0, 6));
                player.teleportTo(player.level(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), 0, 0, true);
            });
            context.waitTicks(4);
            context.takeScreenshot("trainingview-15-way-out");
            server.runOnServer(s -> RpgWorldView.player(s).hurtServer(RpgWorldView.player(s).level(), s.overworld().damageSources().generic(), 1000));
            context.waitTicks(12);
            context.takeScreenshot("trainingview-16-fell");
            context.waitFor(c -> c.level.dimension() != Trainings.DIMENSION, RpgWorldView.CHUNK_TIMEOUT);
            // People walk by here. None of them may push the player away from the knight.
            var stood = context.computeOnClient(c -> c.player.position());
            context.waitTicks(100);
            double moved = context.computeOnClient(c -> c.player.position().distanceTo(stood));
            if (moved > 0.05) throw new AssertionError("pushed " + moved + " blocks aside");
            window(context);
            context.takeScreenshot("trainingview-17-window-records");
            System.out.println("RPG_TRAININGVIEW_COMPLETE");
        }
    }

    private static void window(ClientGameTestContext context) {
        // Someone who walks by may stand in front of the knight for a moment, and would open a window of their own.
        for (int i = 0; i < 20 && context.computeOnClient(c -> !(c.gui.screen() instanceof DialogueScreen)); i++) {
            System.out.println("RPG_TRAININGVIEW looks at " + context.computeOnClient(c -> c.hitResult instanceof EntityHitResult hit ? hit.getEntity() : c.hitResult.getType()));
            if (context.computeOnClient(c -> c.hitResult instanceof EntityHitResult hit && hit.getEntity().getName().getString().equals("기사 가렛"))) {
                context.getInput().pressKey(options -> options.keyUse);
            }
            context.waitTicks(20);
        }
        context.waitFor(c -> c.gui.screen() instanceof DialogueScreen);
        ScreenClicks.click(context, "훈련을 받고 싶어요.");
        context.waitFor(c -> c.gui.screen() instanceof TrainingScreen);
        context.waitTicks(5);
    }

    private static TrainingRun run(MinecraftServer server) {
        return ZoneModule.trainings().run(RpgWorldView.player(server)).orElseThrow();
    }

    private static Boss knight(TrainingRun run) {
        return (Boss) run.mobs().getFirst();
    }

    /** Presses "start" of the so manieth exercise with the mouse, where it is seen. */
    private static void start(ClientGameTestContext context, int which) {
        ScreenClicks.click(context, "시작하기", which);
    }

    private static void inside(ClientGameTestContext context) {
        context.waitFor(c -> c.gui.screen() == null && c.level.dimension() == Trainings.DIMENSION, RpgWorldView.CHUNK_TIMEOUT);
    }

    private static void until(ClientGameTestContext context, TestDedicatedServerContext server, Predicate<TrainingRun> what) {
        for (int i = 0; i < 900; i++) {
            if (server.computeOnServer(s -> what.test(run(s)))) return;
            context.waitTick();
        }
        throw new AssertionError("it never came to it");
    }
}
