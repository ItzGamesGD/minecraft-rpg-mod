package dev.itzgamesgd.rpgmod.gametest.combat;

import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.boss.Bosses;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.combat.skill.Skills;
import dev.itzgamesgd.rpgmod.combat.status.Status;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;

/** Decision 0103: what the skills of wind and ice runes do to enemies. */
public final class ColdWindGameTests extends RuneSkills {
    /** One that is pushed about as easily as any, but does not walk by itself. */
    private static Mob light(GameTestHelper ctx, ServerPlayer player, double dx, double dz) {
        Mob mob = creeper(ctx, player, dx, dz);
        mob.setNoAi(false);
        mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        mob.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        return mob;
    }

    private static Goblin goblin(GameTestHelper ctx, ServerPlayer player, double dx, double dz) {
        Goblin goblin = still(ctx, player, Goblins.type(Goblin.Kind.MOSSEAR), dx, dz);
        goblin.setNoAi(false);
        goblin.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.0001);
        return goblin;
    }

    /** How fast it is, 1 being as fast as ever. */
    private static void speed(GameTestHelper ctx, LivingEntity who, double expected, String why) {
        double now = who.getAttributeValue(Attributes.MOVEMENT_SPEED) / who.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
        ctx.assertTrue(Math.abs(now - expected) < 0.001, why + ": " + expected + ", but " + now);
    }

    @GameTest(maxTicks = 60)
    public void threeQuickCutsMeetOneEnemy(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "wind_1");
        Mob looked = creeper(ctx, player, 0, 2);
        Mob beside = creeper(ctx, player, 1.6, 1.8);
        press(ctx, player, 0);
        ctx.runAfterDelay(20, () -> {
            lost(ctx, looked, 20, "0.6, 0.6 and 0.8");
            ctx.assertTrue(lost(beside) == 0, "and nobody else, lost " + lost(beside));
            leave(ctx, player, looked, beside);
        });
    }

    @GameTest(maxTicks = 60)
    public void bladesOfWindFlyApart(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "wind_1");
        List<BlockPos> floor = new ArrayList<>();
        BlockPos.betweenClosed(player.blockPosition().offset(-5, -1, 0), player.blockPosition().offset(5, -1, 11)).forEach(at -> floor.add(at.immutable()));
        floor.forEach(at -> ctx.getLevel().setBlockAndUpdate(at, Blocks.STONE.defaultBlockState()));
        Mob near = creeper(ctx, player, 0, 1.5);
        Mob aside = creeper(ctx, player, 3, 6.2);
        press(ctx, player, 1);
        ctx.runAfterDelay(20, () -> {
            floor.forEach(at -> ctx.getLevel().setBlockAndUpdate(at, Blocks.AIR.defaultBlockState()));
            lost(ctx, near, 10, "though all three go through it");
            lost(ctx, aside, 10, "the one to the side meets who is there");
            leave(ctx, player, near, aside);
        });
    }

    /** The first press gathers them, the second comes down on them, and without a second nothing falls. */
    @GameTest(maxTicks = 600)
    public void aSecondPressBringsThePlayerDown(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "wind_1");
        Mob far = light(ctx, player, 5, 12);
        Mob below = creeper(ctx, player, 0, 2.5);
        awake(ctx, player, 16).thenExecute(() -> {
            press(ctx, player, 2);
            ctx.assertTrue(Skills.current().press(player, 2) == Skills.Outcome.NOT_NOW, "not in the same moment");
        }).thenExecuteAfter(30, () -> {
            ctx.assertTrue(far.getX() - player.getX() < 3, "the wind draws it to where the player looks, now " + (far.getX() - player.getX()) + " aside");
            ctx.assertTrue(player.getAttributeValue(Attributes.GRAVITY) < player.getAttributeBaseValue(Attributes.GRAVITY) * 0.75, "and holds the player up");
            ctx.assertTrue(lost(below) == 0, "nobody is struck yet");
            double mana = Status.current().vitals().mana(player);
            ctx.assertTrue(Skills.current().press(player, 2) == Skills.Outcome.CAST, "the second press");
            ctx.assertTrue(Status.current().vitals().mana(player) >= mana, "costs nothing");
        }).thenExecuteAfter(20, () -> {
            lost(ctx, below, 19, "1.9 times 10 around where they land");
            ctx.assertTrue(player.getAttributeValue(Attributes.GRAVITY) == player.getAttributeBaseValue(Attributes.GRAVITY), "they fall as ever again");
            ctx.assertTrue(Skills.current().press(player, 2) != Skills.Outcome.CAST, "there is no third");
            leave(ctx, player, far, below);
        });
    }

    @GameTest(maxTicks = 60)
    public void aScoopThrowsUpWhoeverIsNotTooHeavy(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "wind_2");
        Mob enemy = light(ctx, player, 0, 3);
        double from = enemy.getY();
        press(ctx, player, 0);
        ctx.runAfterDelay(14, () -> {
            lost(ctx, enemy, 19, "1.9 times 10");
            ctx.assertTrue(enemy.getY() > from + 0.8, "it is up in the air, " + (enemy.getY() - from));
            leave(ctx, player, enemy);
        });
    }

    @GameTest(maxTicks = 600)
    public void theVacuumDrawsThemToTheBlade(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "wind_2");
        Mob left = light(ctx, player, 2.5, 6);
        Mob right = light(ctx, player, -2.5, 6);
        Mob firm = creeper(ctx, player, 0, 6.6);
        Mob behind = light(ctx, player, 0, -4);
        awake(ctx, player, 8).thenExecute(() -> press(ctx, player, 1)).thenExecuteAfter(11, () -> {
            for (Mob one : List.of(left, right)) ctx.assertTrue(one.distanceTo(player) < 4, "it is drawn in, now " + one.distanceTo(player));
            ctx.assertTrue(Math.abs(behind.getZ() - player.getZ() + 4) < 0.01, "but not who is behind");
        }).thenExecuteAfter(9, () -> {
            for (Mob one : List.of(left, right)) lost(ctx, one, 19, "and cut, 1.9 times 10");
            ctx.assertTrue(lost(firm) == 0, "whoever stands firm stays out there");
            leave(ctx, player, left, right, firm, behind);
        });
    }

    @GameTest(maxTicks = 600)
    public void theCycloneRunsWithThePlayer(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "wind_2");
        Mob near = creeper(ctx, player, 0, 3);
        Mob later = creeper(ctx, player, 0, 12);
        awake(ctx, player, 16).thenExecute(() -> press(ctx, player, 2)).thenExecuteAfter(60, () -> {
            speed(ctx, player, 1.35, "it makes the player faster");
            ctx.assertTrue(lost(near) > 6 + 2.4 * 4 - 0.1 && lost(later) == 0, "it cuts who is near, lost " + lost(near));
            player.snapTo(player.getX(), player.getY(), player.getZ() + 10, 0, 0);
        }).thenExecuteAfter(65, () -> {
            speed(ctx, player, 1, "it is over");
            ctx.assertTrue(lost(later) > 2.4 * 4 - 0.1, "it goes where they go, lost " + lost(later));
            lost(ctx, near, 6 + 24 - lost(later), "ten times in all");
            leave(ctx, player, near, later);
        });
    }

    @GameTest(maxTicks = 160)
    public void frostSlowsAndBreaksOffInSplinters(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "ice_1");
        swings(ctx, player);
        Goblin enemy = goblin(ctx, player, 0, 2.5);
        press(ctx, player, 0);
        ctx.runAfterDelay(12, () -> {
            lost(ctx, enemy, 16, "1.6 times 10");
            speed(ctx, enemy, 1 - 3 * 0.12, "three heaps of frost");
            ctx.assertTrue(!enemy.staggered(), "it is not frozen yet");
        });
        ctx.runAfterDelay(40, () -> {
            double before = lost(enemy);
            strike(player, enemy);
            double own = lost(enemy) - before;
            ctx.assertTrue(own > 9, "the blow itself, " + own);
            ctx.runAfterDelay(3, () -> {
                double more = lost(enemy) - before - own;
                ctx.assertTrue(Math.abs(more - 2.5) < 0.02, "splinters for a quarter, but " + more);
                ctx.assertTrue(enemy.staggered(), "the fourth heap freezes it");
                speed(ctx, enemy, 0, "it cannot move at all");
            });
        });
        ctx.runAfterDelay(100, () -> {
            speed(ctx, enemy, 1, "it has thawed");
            ctx.assertTrue(!enemy.staggered(), "and fights on");
            leave(ctx, player, enemy);
        });
    }

    @GameTest(maxTicks = 120)
    public void aSecondThrustFreezesWhatHasFrost(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "ice_1");
        Goblin enemy = goblin(ctx, player, 1.2, 3.5);
        Goblin aside = goblin(ctx, player, -2.5, 3);
        press(ctx, player, 1);
        ctx.runAfterDelay(12, () -> {
            for (Goblin one : List.of(enemy, aside)) {
                lost(ctx, one, 10, "the fan itself, 1.0 times 10");
                speed(ctx, one, 0.6, "slower by 0.4");
            }
            aside.discard();
            enemy.snapTo(player.getX(), player.getY(), player.getZ() + 2.5, 180, 0);
        });
        ctx.runAfterDelay(25, () -> press(ctx, player, 0));
        ctx.runAfterDelay(35, () -> {
            ctx.assertTrue(enemy.staggered(), "there was frost, and now it is ice");
            speed(ctx, enemy, 0, "it cannot move");
            leave(ctx, player, enemy);
        });
    }

    @GameTest(maxTicks = 200)
    public void mistGathersFrostAndHastensThePlayer(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "ice_1");
        Goblin enemy = goblin(ctx, player, 0, 4);
        press(ctx, player, 2);
        ctx.runAfterDelay(35, () -> {
            speed(ctx, player, 1.25, "the player is faster in it");
            speed(ctx, enemy, 1 - 0.12, "one heap within a second");
        });
        ctx.runAfterDelay(95, () -> ctx.assertTrue(enemy.staggered(), "the fourth freezes it"));
        ctx.runAfterDelay(165, () -> {
            speed(ctx, player, 1, "it is gone");
            ctx.assertTrue(lost(enemy) > 2 * 6 - 0.1 && lost(enemy) < 2 * 7 + 0.1, "0.2 times 10 every second, lost " + lost(enemy));
            leave(ctx, player, enemy);
        });
    }

    @GameTest(maxTicks = 100)
    public void aSpikeFreezesForAMoment(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "ice_2");
        Goblin enemy = goblin(ctx, player, 0, 2.5);
        press(ctx, player, 0);
        ctx.runAfterDelay(14, () -> {
            lost(ctx, enemy, 19, "1.9 times 10");
            ctx.assertTrue(enemy.staggered(), "it is frozen");
            speed(ctx, enemy, 0, "and cannot move");
        });
        ctx.runAfterDelay(50, () -> {
            ctx.assertTrue(!enemy.staggered(), "a little more than a second");
            speed(ctx, enemy, 1, "it walks again");
            leave(ctx, player, enemy);
        });
    }

    @GameTest(maxTicks = 160)
    public void frozenGroundSlowsAndPierces(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "ice_2");
        Mob on = creeper(ctx, player, 1, 4);
        Mob behind = creeper(ctx, player, 0, -3);
        press(ctx, player, 1);
        ctx.runAfterDelay(60, () -> speed(ctx, on, 0.5, "slower by half on it"));
        ctx.runAfterDelay(140, () -> {
            lost(ctx, on, 21, "the blow, 1.1 times 10, and ten times 1");
            speed(ctx, on, 1, "the ice is gone");
            ctx.assertTrue(lost(behind) == 0, "it lies only ahead");
            leave(ctx, player, on, behind);
        });
    }

    /** Whoever is frozen again and again gets out of it in between, and a boss is only slowed. */
    @GameTest(maxTicks = 160)
    public void spikesAllAroundFreezeAllButABoss(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "ice_2");
        Goblin ahead = goblin(ctx, player, 0, 4);
        Goblin behind = goblin(ctx, player, 0, -4);
        Boss boss = still(ctx, player, Bosses.type(Bosses.Kind.BANDIT_CHIEF), 4, 0);
        press(ctx, player, 2);
        ctx.runAfterDelay(16, () -> {
            for (Goblin one : List.of(ahead, behind)) {
                lost(ctx, one, 20, "2.0 times 10");
                ctx.assertTrue(one.staggered(), "and it is frozen");
            }
            speed(ctx, boss, 0.55, "a boss is slowed by 0.45");
        });
        ctx.runAfterDelay(55, () -> {
            ctx.assertTrue(!ahead.staggered(), "two seconds");
            again(ctx, player, 2);
        });
        ctx.runAfterDelay(72, () -> {
            ctx.assertTrue(!ahead.staggered(), "right after them it stands firm");
            speed(ctx, ahead, 0.55, "and is only slowed, like a boss");
            speed(ctx, boss, 0.55, "which still is");
            leave(ctx, player, ahead, behind, boss);
        });
    }
}
