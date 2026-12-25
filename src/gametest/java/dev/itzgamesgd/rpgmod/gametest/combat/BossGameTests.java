package dev.itzgamesgd.rpgmod.gametest.combat;

import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.boss.BossAction;
import dev.itzgamesgd.rpgmod.combat.boss.BossPlan;
import dev.itzgamesgd.rpgmod.combat.boss.Bosses;
import dev.itzgamesgd.rpgmod.combat.moves.CombatMoves;
import dev.itzgamesgd.rpgmod.combat.moves.MoveLessons;
import dev.itzgamesgd.rpgmod.combat.moves.MovePress;
import dev.itzgamesgd.rpgmod.core.event.BossFightLost;
import dev.itzgamesgd.rpgmod.core.event.MobKilled;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;

/**
 * Decision 0038: the bandit chief against players on a real server, in the numbers of its file. A fight reaches further
 * than a test's own ground, so each has a floor of its own high above the others.
 */
public final class BossGameTests {
    private static final MovePress DODGE = new MovePress(false, 0, 0);
    private static final MovePress PARRY = new MovePress(true, 0, 0);
    private static final List<UUID> KILLERS = new CopyOnWriteArrayList<>();
    private static final List<UUID> LOSERS = new CopyOnWriteArrayList<>();

    static {
        RpgEvents.listen(BossFightLost.class, e -> LOSERS.add(e.player().getUUID()));
        RpgEvents.listen(MobKilled.class, e -> {
            if (e.mob() instanceof Boss) KILLERS.add(e.player().getUUID());
        });
    }

    private static final class Fight {
        final GameTestHelper ctx;
        final ServerLevel level;
        final BlockPos middle;
        final Boss boss;
        final BossPlan plan;
        final List<ServerPlayer> players = new ArrayList<>();
        boolean over;

        Fight(GameTestHelper ctx, int floor) {
            this(ctx, floor, Bosses.Kind.BANDIT_CHIEF);
        }

        Fight(GameTestHelper ctx, int floor, Bosses.Kind kind) {
            this.ctx = ctx;
            plan = Bosses.plan(Bosses.type(kind));
            level = ctx.getLevel();
            middle = ctx.absolutePos(new BlockPos(4, floor, 4));
            for (BlockPos at : BlockPos.betweenClosed(middle.offset(-8, -1, -8), middle.offset(8, -1, 8))) level.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
            boss = Bosses.type(kind).spawn(level, middle, EntitySpawnReason.COMMAND);
            // Rooted, so that how far away a player is stays what the test says.
            boss.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
            // With its back to where the players stand. The game would turn it any way; it has to find them itself.
            boss.snapTo(boss.getX(), boss.getY(), boss.getZ(), 180, 0);
            boss.setYHeadRot(180);
            boss.setYBodyRot(180);
        }

        ServerPlayer join(double distance) {
            ServerPlayer player = SurvivalPlayer.join(ctx);
            player.getInventory().clearContent();
            PlayerProfiles profiles = PlayerProfiles.of(level.getServer());
            profiles.reset(player.getUUID());
            profiles.update(player.getUUID(), p -> p.withUnlock(MoveLessons.MOVES));
            put(player, distance);
            player.setHealth(20);
            players.add(player);
            return player;
        }

        void put(ServerPlayer player, double distance) {
            player.snapTo(middle.getX() + 0.5, middle.getY(), middle.getZ() + 0.5 + distance, 180, 0);
            player.setOnGround(true);
        }

        void eachTick(Runnable what) {
            ctx.onEachTick(() -> {
                if (over) return;
                players.forEach(p -> p.setOnGround(true));
                what.run();
            });
        }

        /** Presses so many ticks before each blow, and says at each one what became of it. */
        void answering(ServerPlayer player, MovePress press, int early, java.util.function.BiConsumer<BossAction, Float> atBlow) {
            float[] health = {20};
            BossAction[] now = {BossAction.NONE};
            int[] into = {-1};
            eachTick(() -> {
                // What fell in the boss's tick just now belongs to the action before this look.
                if (into[0] >= 0 && now[0].strikes().contains(into[0] + 1)) {
                    float lost = health[0] - player.getHealth();
                    player.setHealth(20);
                    atBlow.accept(now[0], lost);
                }
                if (over) return;
                health[0] = player.getHealth();
                now[0] = boss.action();
                into[0] = boss.attackTicks();
                if (into[0] >= 0 && press != null && now[0].strikes().contains(into[0] + early)) CombatMoves.current().press(player, press);
            });
        }

        void hurt(ServerPlayer by, float amount) {
            
            boss.hurtServer(level, level.damageSources().playerAttack(by), amount);
        }

        void leave() {
            over = true;
            boss.discard();
            players.forEach(p -> level.getServer().getPlayerList().remove(p));
            for (BlockPos at : BlockPos.betweenClosed(middle.offset(-8, -1, -8), middle.offset(8, -1, 8))) level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
            ctx.succeed();
        }
    }

    @GameTest(maxTicks = 1200)
    public void bossHitsWhoeverStandsStillWithEveryAttack(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 40);
        ServerPlayer player = fight.join(2);
        List<String> seen = new ArrayList<>();
        fight.answering(player, null, 0, (action, lost) -> {
            double damage = fight.plan.attacks().get(action.animation()).damage();
            ctx.assertTrue(Math.abs(lost - damage) < 0.01, action.animation() + " should hurt for " + damage + ", did " + lost);
            if (!seen.contains(action.animation())) seen.add(action.animation());
            if (seen.size() == 3) fight.leave();
        });
        // Which attack comes is chance. With both cuts seen, step to where only the smash reaches, but not between two blows.
        fight.eachTick(() -> {
            if (seen.contains("sweep") && seen.contains("double") && fight.boss.attackTicks() < 0) fight.put(player, 4.2);
        });
    }

    // Which attack comes is chance, and red ones cannot be parried, so four yellow blows may take long.
    @GameTest(maxTicks = 1200)
    public void bossYellowBlowsCanBeParriedAndFillTheGauge(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 60);
        ServerPlayer player = fight.join(2);
        int[] parried = {0};
        fight.answering(player, PARRY, 2, (action, lost) -> {
            if (action.animation().equals("smash")) {
                ctx.assertTrue(lost > 0, "no guard should turn a red blow aside");
                return;
            }
            ctx.assertTrue(lost == 0, "a parried " + action.animation() + " should not hurt, did " + lost);
            parried[0]++;
            int full = fight.plan.groggy().full();
            int expected = parried[0] * fight.plan.groggy().parry();
            if (expected < full) {
                ctx.assertTrue(fight.boss.gauge() == expected, "the gauge should be " + expected + ", is " + fight.boss.gauge());
                ctx.assertTrue(!fight.boss.staggered(), "one parry does not stop a boss");
                return;
            }
            ctx.assertTrue(fight.boss.staggered() && fight.boss.attackTicks() < 0, "a full gauge should bring it down");
            fight.over = true;
            fight.boss.getAttribute(Attributes.ARMOR).setBaseValue(0);
            float before = fight.boss.getHealth();
            fight.hurt(player, 4);
            ctx.assertTrue(Math.abs(before - fight.boss.getHealth() - 6) < 0.01, "4 damage should count 1.5 times, took " + (before - fight.boss.getHealth()));
            int ticks = fight.plan.groggy().ticks();
            ctx.runAfterDelay(ticks - 5, () -> ctx.assertTrue(fight.boss.staggered(), "it should still be down"));
            ctx.runAfterDelay(ticks + 5, () -> {
                ctx.assertTrue(!fight.boss.staggered() && fight.boss.gauge() == 0, "it should be up again, with an empty gauge");
                ctx.assertTrue(player.getHealth() == 20, "nothing should hit while it is down");
                fight.leave();
            });
        });
    }

    @GameTest(maxTicks = 400)
    public void bossRedBlowCanBeDodgedAndTheCounterFillsTheGauge(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 80);
        // From here only the smash reaches.
        ServerPlayer player = fight.join(4.2);
        fight.answering(player, DODGE, 4, (action, lost) -> {
            ctx.assertTrue(action.animation().equals("smash"), "only the smash should reach, not " + action.animation());
            ctx.assertTrue(lost == 0, "the blow should go through the dodge, did " + lost);
            ctx.assertTrue(CombatMoves.current().counterOpen(player), "a dodged blow should open the counter");
            player.attack(fight.boss);
            ctx.assertTrue(fight.boss.gauge() == fight.plan.groggy().counter(), "the counter should fill the gauge, is " + fight.boss.gauge());
            fight.leave();
        });
    }

    @GameTest(maxTicks = 400)
    public void bossRedCircleStaysWhereItWasDrawn(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 100);
        ServerPlayer player = fight.join(4.2);
        fight.answering(player, null, 0, (action, lost) -> {
            ctx.assertTrue(lost == 0, "whoever walked out of the circle should not be hit, lost " + lost);
            fight.leave();
        });
        fight.eachTick(() -> {
            if (fight.boss.attackTicks() == 10) fight.put(player, 4.2 + fight.plan.attacks().get("smash").reach() + 0.5);
        });
    }

    @GameTest(maxTicks = 1200)
    public void bossSecondPhaseFollowsUp(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 120);
        ServerPlayer player = fight.join(2);
        boolean[] roared = {false};
        String[] last = {""};
        fight.eachTick(() -> {
            player.setHealth(20);
            if (!fight.boss.fighting()) return;
            if (!fight.boss.inSecondPhase()) {
                fight.boss.setHealth(fight.boss.getMaxHealth() * 0.5F);
                return;
            }
            String now = fight.boss.action().animation();
            if (now.equals(BossAction.ROAR)) roared[0] = true;
            // At once: no tick without an attack between the two.
            if (last[0].equals("sweep") && !now.equals("sweep")) {
                ctx.assertTrue(roared[0], "the second phase should begin with a roar");
                ctx.assertTrue(now.equals("smash"), "a sweep should lead to a smash now, not to '" + now + "'");
                fight.leave();
            }
            last[0] = now;
        });
    }

    /** Decision 0072: halfway through, stone grows out of him, and shoots out of the ground in a line. Far off is not safe; one step aside is. */
    @GameTest(maxTicks = 1200)
    public void theMercenarysStonesComeInALine(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 180, Bosses.Kind.STONE_MERCENARY);
        ServerPlayer player = fight.join(7);
        double damage = fight.plan.attacks().get("stones").damage();
        boolean[] hit = {false};
        fight.answering(player, null, 0, (action, lost) -> {
            if (!fight.boss.inSecondPhase()) return;
            if (!hit[0]) {
                ctx.assertTrue(Math.abs(lost - damage) < 0.01, "whoever stands in the line is hit from afar for " + damage + ", was " + lost);
                ctx.assertTrue(stones(fight) > 8, "one sees them, there are " + stones(fight));
            }
            else {
                ctx.assertTrue(lost == 0, "whoever stepped aside is not, lost " + lost);
                fight.leave();
            }
            hit[0] = true;
        });
        fight.eachTick(() -> {
            if (fight.boss.fighting() && !fight.boss.inSecondPhase()) {
                ctx.assertTrue(!fight.boss.changed(), "nothing grows out of him yet");
                fight.boss.setHealth(fight.boss.getMaxHealth() * 0.5F);
            }
            if (fight.boss.inSecondPhase()) ctx.assertTrue(fight.boss.changed(), "the client can see it");
            if (hit[0] && fight.boss.attackTicks() == 12) player.snapTo(player.getX() + 2, player.getY(), player.getZ());
            if (!hit[0] || fight.boss.attackTicks() != 10) return;
            ctx.assertTrue(stones(fight) == 0, "those of the last time have sunk back into the ground, there are " + stones(fight));
        });
    }

    private static int stones(Fight fight) {
        return fight.level.getEntitiesOfClass(Display.BlockDisplay.class, fight.boss.getBoundingBox().inflate(14), Entity::isAlive).size();
    }

    @GameTest(maxTicks = 400)
    public void bossStartsOverWhenEveryoneHasLeft(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 140);
        ServerPlayer player = fight.join(2);
        ctx.runAfterDelay(20, () -> {
            ctx.assertTrue(fight.boss.fighting(), "someone this close should start the fight");
            fight.hurt(player, (float) fight.plan.health() * 0.6F);
            fight.put(player, 40);
        });
        // A step too far is no flight.
        ctx.runAfterDelay(80, () -> {
            ctx.assertTrue(fight.boss.fighting() && fight.boss.inSecondPhase(), "it should wait a moment before it gives up");
            float before = fight.boss.getHealth();
            fight.hurt(player, 20);
            ctx.assertTrue(fight.boss.getHealth() == before, "nobody hurts it from outside");
        });
        ctx.runAfterDelay(340, () -> {
            ctx.assertTrue(!fight.boss.fighting() && !fight.boss.inSecondPhase(), "the fight should be over");
            ctx.assertTrue(LOSERS.contains(player.getUUID()), "whoever left should be told that it was lost");
            ctx.assertTrue(fight.boss.getHealth() == fight.plan.health(), "it should be whole again, has " + fight.boss.getHealth());
            fight.put(player, 2);
        });
        ctx.runAfterDelay(350, () -> {
            ctx.assertTrue(fight.boss.fighting(), "whoever comes back can try again");
            fight.leave();
        });
    }

    @GameTest(maxTicks = 200)
    public void bossGrowsWithEveryPlayerAndCountsForAll(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 160);
        ServerPlayer first = fight.join(2);
        ctx.runAfterDelay(10, () -> {
            float before = fight.boss.getHealth();
            fight.boss.getAttribute(Attributes.ARMOR).setBaseValue(0);
            fight.hurt(first, 30);
            ctx.assertTrue(Math.abs(before - fight.boss.getHealth() - 30) < 0.01, "alone, 30 damage should count as 30");
            fight.join(-2);
        });
        ctx.runAfterDelay(40, () -> {
            float before = fight.boss.getHealth();
            fight.hurt(first, 30);
            double expected = 30 / (1 + fight.plan.healthPerExtraPlayer());
            ctx.assertTrue(Math.abs(before - fight.boss.getHealth() - expected) < 0.01, "with two, 30 damage should count as " + expected + ", took " + (before - fight.boss.getHealth()));
        });
        ctx.runAfterDelay(60, () -> {
            ServerPlayer second = fight.players.get(1);
            fight.hurt(second, 100000);
            ctx.assertTrue(!fight.boss.isAlive(), "it can die");
            ctx.assertTrue(KILLERS.contains(first.getUUID()) && KILLERS.contains(second.getUUID()), "it should count for both");
            fight.leave();
        });
    }
}
