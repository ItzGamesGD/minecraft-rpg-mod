package dev.itzgamesgd.rpgmod.gametest.combat;

import dev.itzgamesgd.rpgmod.RpgMod;
import dev.itzgamesgd.rpgmod.combat.boss.Boss;
import dev.itzgamesgd.rpgmod.combat.boss.BossPlan;
import dev.itzgamesgd.rpgmod.combat.boss.Bosses;
import dev.itzgamesgd.rpgmod.combat.fight.Action;
import dev.itzgamesgd.rpgmod.combat.fight.Blow;
import dev.itzgamesgd.rpgmod.combat.moves.CombatMoves;
import dev.itzgamesgd.rpgmod.combat.moves.MoveLessons;
import dev.itzgamesgd.rpgmod.combat.moves.MovePress;
import dev.itzgamesgd.rpgmod.core.RaidLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.event.BossFightLost;
import dev.itzgamesgd.rpgmod.core.event.MobKilled;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.core.sound.Soundtrack;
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
import net.minecraft.world.phys.Vec3;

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
        /** Of its floor, from the middle. One that keeps away from people needs more. */
        final int wide;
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
            wide = kind == Bosses.Kind.FALLEN_ELF ? 13 : 8;
            level = ctx.getLevel();
            middle = ctx.absolutePos(new BlockPos(4, floor, 4));
            for (BlockPos at : floor()) level.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
            // Only the test's own chunks are awake, and which land that is differs from run to run. Whoever left it would stand still.
            for (int x = -1; x <= 1; x++) {
                for (int z = -2; z <= 2; z++) level.setChunkForced((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z, true);
            }
            // Nothing stands above the sky.
            ctx.assertTrue(level.getBlockState(middle.below()).is(Blocks.STONE), "there is no ground at " + middle);
            boss = Bosses.type(kind).spawn(level, middle, EntitySpawnReason.COMMAND);
            // Rooted, so that how far away a player is stays what the test says.
            boss.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
            // With its back to where the players stand. The game would turn it any way; it has to find them itself.
            boss.snapTo(boss.getX(), boss.getY(), boss.getZ(), 180, 0);
            boss.setYHeadRot(180);
            boss.setYBodyRot(180);
        }

        private Iterable<BlockPos> floor() {
            return BlockPos.betweenClosed(middle.offset(-wide, -1, -wide), middle.offset(wide, -1, wide));
        }

        /** Lets it go where it likes. */
        void free() {
            boss.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.28);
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
            player.setYHeadRot(180);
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
        void answering(ServerPlayer player, MovePress press, int early, java.util.function.BiConsumer<Action, Float> atBlow) {
            float[] health = {20};
            Action[] now = {Action.NONE};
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

        /** Says after each whole attack how much it has hurt this one, who is whole again before every blow. */
        void after(ServerPlayer player, java.util.function.BiConsumer<String, Float> what) {
            String[] name = {""};
            float[] lost = {0};
            eachTick(() -> {
                lost[0] += 20 - player.getHealth();
                player.setHealth(20);
                if (boss.attackName().equals(name[0])) return;
                if (!name[0].isEmpty()) what.accept(name[0], lost[0]);
                lost[0] = 0;
                name[0] = boss.attackName();
            });
        }

        /** What all of its blows do together. */
        double damage(String attack) {
            return plan.attacks().get(attack).attack().blows().stream().mapToDouble(blow -> blow.damage() * (blow.shape() == Blow.Shape.RETURNS ? 2 : 1)).sum();
        }

        void hurt(ServerPlayer by, float amount) {
            boss.hurtServer(level, level.damageSources().playerAttack(by), amount);
        }

        void leave() {
            over = true;
            boss.discard();
            players.forEach(p -> level.getServer().getPlayerList().remove(p));
            for (BlockPos at : floor()) level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
            ctx.succeed();
        }
    }

    /** One after the other, all of them in full on somebody who does nothing. */
    private static void everyAttackMeets(GameTestHelper ctx, int floor, Bosses.Kind kind, String... names) {
        Fight fight = new Fight(ctx, floor, kind);
        ServerPlayer player = fight.join(2);
        int[] next = {0};
        // Everything it can do, whatever it takes until it does.
        if (fight.plan.stones().isPresent()) fight.boss.breakStones(fight.plan.stones().get().count() - 1);
        fight.boss.only(names[0]);
        fight.after(player, (name, lost) -> {
            double damage = fight.damage(name);
            ctx.assertTrue(name.equals(names[next[0]]), "it was told to " + names[next[0]] + ", not to " + name);
            ctx.assertTrue(Math.abs(lost - damage) < 0.01, name + " should hurt for " + damage + ", did " + lost);
            if (++next[0] == names.length) fight.leave();
            else fight.boss.only(names[next[0]]);
        });
    }

    @GameTest(maxTicks = 400)
    public void everyAttackOfTheLeaderMeets(GameTestHelper ctx) {
        everyAttackMeets(ctx, 260, Bosses.Kind.GOBLIN_LEADER, "sweep", "smash");
    }

    @GameTest(maxTicks = 800)
    public void everyAttackOfTheChiefMeets(GameTestHelper ctx) {
        everyAttackMeets(ctx, 40, Bosses.Kind.BANDIT_CHIEF, "sweep", "double", "chop", "throw", "whirl");
    }

    @GameTest(maxTicks = 800)
    public void everyAttackOfTheMercenaryMeets(GameTestHelper ctx) {
        everyAttackMeets(ctx, 280, Bosses.Kind.STONE_MERCENARY, "sweep", "flurry", "feint", "behind", "stones", "following");
    }

    /** Decision 0083: whoever sees its bar hears its music, and nobody else. */
    @GameTest(maxTicks = 100)
    public void aBossHasItsMusic(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 240);
        ServerPlayer player = fight.join(6);
        ctx.runAfterDelay(20, () -> {
            ctx.assertTrue(fight.plan.music().isPresent() && Soundtrack.heard(player).equals(fight.plan.music()), "the music of the fight is " + Soundtrack.heard(player));
            fight.put(player, 60);
        });
        ctx.runAfterDelay(30, () -> {
            ctx.assertTrue(Soundtrack.heard(player).isEmpty(), "far away there is none, but " + Soundtrack.heard(player));
            fight.put(player, 6);
        });
        ctx.runAfterDelay(40, () -> {
            ctx.assertTrue(Soundtrack.heard(player).isPresent(), "back in the fight it is heard again");
            fight.boss.discard();
            ctx.assertTrue(Soundtrack.heard(player).isEmpty(), "without the boss there is none, but " + Soundtrack.heard(player));
            fight.leave();
        });
    }

    @GameTest(maxTicks = 100)
    public void anExerciseHasNoMusic(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 210, Bosses.Kind.SPARRING_KNIGHT);
        ServerPlayer player = fight.join(6);
        ctx.runAfterDelay(20, () -> {
            ctx.assertTrue(fight.boss.fighting() && Soundtrack.heard(player).isEmpty(), "somebody who only teaches has none, but " + Soundtrack.heard(player));
            fight.leave();
        });
    }

    @GameTest(maxTicks = 600)
    public void bossYellowBlowsCanBeParriedAndFillTheGauge(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 60);
        ServerPlayer player = fight.join(2);
        fight.boss.only("double");
        int[] parried = {0};
        fight.answering(player, PARRY, 2, (action, lost) -> {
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

    /** No guard turns a red blow aside; the dodge does, and opens the counter. */
    /** Decision 0094. What it does only once stones are broken is told to it as well. */
    @GameTest(maxTicks = 900)
    public void everyAttackOfTheFallenElfMeets(GameTestHelper ctx) {
        everyAttackMeets(ctx, 195, Bosses.Kind.FALLEN_ELF, "volley", "circles", "lash", "rain", "fade");
    }

    /** Decision 0094: a blow does little while it stands; answered and struck often enough it goes down, and each time one stone breaks. */
    @GameTest(maxTicks = 700)
    public void theFallenElfIsFreedStoneByStone(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 225, Bosses.Kind.FALLEN_ELF);
        ServerPlayer player = fight.join(3);
        player.setPermanentlyInvulnerable(true);
        int[] since = {0};
        fight.boss.only("");
        fight.eachTick(() -> {
            Boss boss = fight.boss;
            if (!boss.fighting() || boss.entering() || boss.action().animation().equals(Action.ROAR) || ++since[0] < 5) return;
            since[0] = 0;
            int stones = boss.stones();
            double third = boss.getMaxHealth() / 3;
            ctx.assertTrue(boss.phase() == 4 - stones, stones + " stones in phase " + boss.phase());
            float before = boss.getHealth();
            boss.damageCooldownTime = 0;
            fight.hurt(player, 20);
            ctx.assertTrue(Math.abs(before - boss.getHealth() - 20 * 0.2) < 0.1, "its magic turns most of a blow aside, but it lost " + (before - boss.getHealth()));
            boss.damageCooldownTime = 0;
            fight.hurt(player, 5000);
            ctx.assertTrue(boss.stones() == stones && boss.getHealth() > third * (stones - 1), "no stone breaks while it stands");
            for (int i = 0; i < 5 && !boss.staggered(); i++) boss.stagger(dev.itzgamesgd.rpgmod.combat.moves.Staggers.Cause.PARRY, 0, 0);
            ctx.assertTrue(boss.staggered(), "five answers bring it down");
            boss.damageCooldownTime = 0;
            fight.hurt(player, 5000);
            if (stones > 1) {
                ctx.assertTrue(boss.stones() == stones - 1 && Math.abs(boss.getHealth() - third * (stones - 1)) < 0.1, "one stone breaks, not " + (stones - boss.stones()) + ", health " + boss.getHealth());
                return;
            }
            ctx.assertTrue(boss.isDeadOrDying() && !boss.isRemoved() && boss.action().animation().equals(Action.SAVED), "with the last one it is free, and kneels");
            ctx.assertTrue(KILLERS.contains(player.getUUID()), "which counts");
            fight.leave();
        });
    }

    /** Decision 0094: it does not stay beside whoever comes near, and never leaves its ground for that. */
    @GameTest(maxTicks = 300)
    public void theFallenElfIsSomewhereElseOnceSomebodyIsNear(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 270, Bosses.Kind.FALLEN_ELF);
        ServerPlayer player = fight.join(3);
        player.setPermanentlyInvulnerable(true);
        // Whoever is rooted stays where it is.
        fight.free();
        fight.boss.only("fade");
        fight.eachTick(() -> {
            if (!fight.boss.attackName().equals("fade") || fight.boss.attackTicks() < 40) return;
            double away = fight.boss.distanceTo(player);
            ctx.assertTrue(away > 7, "it is only " + away + " away");
            ctx.assertTrue(!fight.level.getBlockState(BlockPos.containing(fight.boss.position()).below()).isAir(), "there is nothing under it");
            fight.leave();
        });
    }

    @GameTest(maxTicks = 400)
    public void bossRedBlowCanBeDodgedAndTheCounterFillsTheGauge(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 80);
        ServerPlayer player = fight.join(4.2);
        fight.boss.only("chop");
        boolean[] dodges = {false};
        fight.eachTick(() -> {
            int left = 24 - fight.boss.attackTicks();
            if (fight.boss.attackTicks() >= 0 && left == (dodges[0] ? 4 : 2)) CombatMoves.current().press(player, dodges[0] ? DODGE : PARRY);
        });
        fight.answering(player, null, 0, (action, lost) -> {
            if (!dodges[0]) {
                ctx.assertTrue(lost > 0, "no guard should turn a red blow aside");
                dodges[0] = true;
                return;
            }
            ctx.assertTrue(lost == 0, "the blow should go through the dodge, did " + lost);
            ctx.assertTrue(CombatMoves.current().counterOpen(player), "a dodged blow should open the counter");
            player.attack(fight.boss);
            ctx.assertTrue(fight.boss.gauge() == fight.plan.groggy().counter(), "the counter should fill the gauge, is " + fight.boss.gauge());
            fight.leave();
        });
    }

    @GameTest(maxTicks = 400)
    public void bossRedCircleStaysWhereItWasDrawn(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 100, Bosses.Kind.GOBLIN_LEADER);
        ServerPlayer player = fight.join(4.2);
        fight.boss.only("smash");
        fight.after(player, (name, lost) -> {
            ctx.assertTrue(lost == 0, "whoever walked out of the circle should not be hit, lost " + lost);
            fight.leave();
        });
        fight.eachTick(() -> {
            if (fight.boss.attackTicks() == 10) fight.put(player, 4.2 + 2.6 + 0.5);
        });
    }

    /** Decision 0082: the axe goes where he has aimed it, whether he strikes with it or throws it. Then it is not in his hand for a moment. */
    @GameTest(maxTicks = 400)
    public void theChiefsAxeGoesWhereHeHasAimed(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 300);
        ServerPlayer player = fight.join(4.2);
        fight.boss.only("chop");
        boolean[] thrown = {false};
        fight.after(player, (name, lost) -> {
            ctx.assertTrue(lost == 0, "whoever stepped aside of a " + name + " should not be hit, lost " + lost);
            fight.put(player, 4.2);
            if (name.equals("throw")) {
                ctx.assertTrue(thrown[0], "it left his hand");
                ctx.assertFalse(fight.boss.getMainHandItem().isEmpty(), "and is back in it");
                fight.leave();
            }
            fight.boss.only("throw");
        });
        fight.eachTick(() -> {
            // Both are aimed 14 ticks before.
            int aimed = fight.boss.attackName().equals("throw") ? 16 : 10;
            if (fight.boss.attackTicks() == aimed + 1) player.snapTo(player.getX() + 2.5, player.getY(), player.getZ());
            thrown[0] |= fight.boss.getMainHandItem().isEmpty();
        });
    }

    /** Decision 0082: he turns and turns, comes along, and is dazed afterwards. */
    @GameTest(maxTicks = 400)
    public void theChiefsWhirlComesAlong(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 70);
        ServerPlayer player = fight.join(6);
        fight.free();
        fight.boss.only("whirl");
        float[] after = {0};
        fight.eachTick(() -> {
            if (fight.boss.attackTicks() > 73) after[0] += 20 - player.getHealth();
        });
        fight.after(player, (name, lost) -> {
            ctx.assertTrue(lost >= 9, "whoever stays is reached by at least three of the five, lost " + lost);
            ctx.assertTrue(after[0] == 0, "nothing hits any more once he reels, lost " + after[0]);
            fight.leave();
        });
    }

    @GameTest(maxTicks = 600)
    public void bossSecondPhaseFollowsUp(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 120);
        ServerPlayer player = fight.join(2);
        fight.boss.only("sweep");
        boolean[] roared = {false};
        String[] last = {""};
        fight.eachTick(() -> {
            player.setHealth(20);
            if (!fight.boss.fighting()) return;
            if (!fight.boss.inSecondPhase()) {
                fight.boss.setHealth(fight.boss.getMaxHealth() * 0.5F);
                return;
            }
            if (fight.boss.action().animation().equals(Action.ROAR)) roared[0] = true;
            String now = fight.boss.attackName();
            // At once: no tick without an attack between the two.
            if (last[0].equals("sweep") && !now.equals("sweep")) {
                ctx.assertTrue(roared[0], "the second phase should begin with a roar");
                ctx.assertTrue(now.equals("chop"), "a sweep should lead to a chop now, not to '" + now + "'");
                fight.leave();
            }
            last[0] = now;
        });
    }

    /** Decision 0082: it hops back and runs, once through whoever stays, and into a wall behind whoever does not. */
    @GameTest(maxTicks = 700)
    public void theLeaderRunsIntoTheWallBehindWhoeverStepsAside(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 90, Bosses.Kind.GOBLIN_LEADER);
        ServerPlayer player = fight.join(3);
        fight.free();
        fight.boss.only("charge");
        boolean[] aside = {false};
        fight.after(player, (name, lost) -> {
            if (aside[0]) return;
            ctx.assertTrue(Math.abs(lost - fight.damage("charge")) < 0.01, "it runs through them once, for " + fight.damage("charge") + ", did " + lost);
            ctx.assertFalse(fight.boss.staggered(), "nothing stopped it");
            aside[0] = true;
            // Once more, against a wall.
            fight.boss.snapTo(fight.middle.getX() + 0.5, fight.middle.getY(), fight.middle.getZ() + 0.5);
            for (BlockPos at : BlockPos.betweenClosed(fight.middle.offset(-3, 0, 5), fight.middle.offset(3, 3, 5))) fight.level.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
        });
        fight.eachTick(() -> {
            if (!aside[0]) return;
            if (fight.boss.attackTicks() == 26) player.snapTo(player.getX() + 3, player.getY(), player.getZ());
            if (!fight.boss.staggered()) return;
            ctx.assertTrue(fight.boss.gauge() == 0, "nobody needed to fill the gauge for it, it is at " + fight.boss.gauge());
            ctx.assertTrue(player.getHealth() == 20, "and they are whole");
            for (BlockPos at : BlockPos.betweenClosed(fight.middle.offset(-3, 0, 5), fight.middle.offset(3, 3, 5))) fight.level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
            fight.leave();
        });
    }

    /** Decision 0082: he is gone from where one looks, and strikes from behind. */
    @GameTest(maxTicks = 400)
    public void theMercenaryStrikesFromBehind(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 110, Bosses.Kind.STONE_MERCENARY);
        ServerPlayer player = fight.join(4);
        fight.free();
        fight.boss.only("behind");
        fight.eachTick(() -> {
            // They look at where he was.
            if (fight.boss.attackTicks() < 14) return;
            ctx.assertTrue(fight.boss.getZ() > player.getZ() + 1, "he should be behind them, is at " + fight.boss.position() + " of " + player.position());
        });
        fight.after(player, (name, lost) -> {
            ctx.assertTrue(Math.abs(lost - fight.damage("behind")) < 0.01, "and strikes for " + fight.damage("behind") + ", did " + lost);
            fight.leave();
        });
    }

    /** Decision 0082: three times where one stands just then. Whoever keeps running is never there. */
    @GameTest(maxTicks = 400)
    public void theMercenarysCirclesFollowWhoeverRuns(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 50, Bosses.Kind.STONE_MERCENARY);
        ServerPlayer player = fight.join(4);
        fight.boss.only("following");
        fight.eachTick(() -> {
            // Each is drawn when the one before it bursts.
            if (List.of(8, 32, 48).contains(fight.boss.attackTicks())) player.snapTo(player.getX() + (fight.boss.attackTicks() == 32 ? -3 : 3), player.getY(), player.getZ());
        });
        fight.after(player, (name, lost) -> {
            ctx.assertTrue(lost == 0, "whoever runs is not hit, lost " + lost);
            fight.leave();
        });
    }

    /** Decision 0072: halfway through, stone grows out of him, and shoots out of the ground in a line. Far off is not safe; one step aside is. */
    @GameTest(maxTicks = 600)
    public void theMercenarysStonesComeInALine(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 180, Bosses.Kind.STONE_MERCENARY);
        ServerPlayer player = fight.join(7);
        fight.boss.only("");
        double damage = fight.damage("stones");
        boolean[] hit = {false};
        fight.answering(player, null, 0, (action, lost) -> {
            if (!hit[0]) {
                ctx.assertTrue(Math.abs(lost - damage) < 0.01, "whoever stands in the line is hit from afar for " + damage + ", was " + lost);
                ctx.assertTrue(stones(fight) >= 5, "one sees them, there are " + stones(fight));
                ctx.assertTrue(fight.level.getEntitiesOfClass(Display.BlockDisplay.class, player.getBoundingBox().inflate(0.6), Entity::isAlive).isEmpty(), "but none right in front of their eyes");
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
            if (fight.boss.inSecondPhase()) {
                ctx.assertTrue(fight.boss.changed(), "the client can see it");
                fight.boss.only("stones");
            }
            if (hit[0] && fight.boss.attackTicks() == 12) player.snapTo(player.getX() + 2, player.getY(), player.getZ());
            if (!hit[0] || fight.boss.attackTicks() != 10) return;
            ctx.assertTrue(stones(fight) == 0, "those of the last time have sunk back into the ground, there are " + stones(fight));
        });
    }

    private static int stones(Fight fight) {
        return fight.level.getEntitiesOfClass(Display.BlockDisplay.class, fight.boss.getBoundingBox().inflate(14), Entity::isAlive).size();
    }

    /** Decision 0085: whoever is sent after somebody who walks on goes after them. It does not wait where they were when it came. */
    @GameTest(maxTicks = 420)
    public void whoeverIsSentAfterSomebodyComesUpToThem(GameTestHelper ctx) {
        ServerLevel level = ctx.getLevel();
        BlockPos middle = ctx.absolutePos(new BlockPos(4, 225, 4));
        List<BlockPos> floor = BlockPos.betweenClosedStream(middle.offset(-1, -1, -40), middle.offset(1, -1, 40)).map(BlockPos::immutable).toList();
        for (int x = -1; x <= 1; x++) {
            for (int z = -3; z <= 3; z++) level.setChunkForced((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z, true);
        }
        floor.forEach(at -> level.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState()));
        ServerPlayer player = SurvivalPlayer.join(ctx);
        PlayerProfiles.of(level.getServer()).reset(player.getUUID());
        Vec3 at = Vec3.atBottomCenterOf(middle);
        player.snapTo(at.x, at.y, at.z + 36);
        RaidLookup raids = RpgMod.services().find(RaidLookup.class).orElseThrow();
        ctx.startSequence()
                .thenExecuteAfter(20, () -> raids.send(player, List.of(RpgIds.id("goblin_leader")), at.add(0, 0, 6)))
                .thenExecuteAfter(30, () -> {
                    ctx.assertTrue(raids.standing(player).size() == 1, "nobody came");
                    // They have gone on, out of the ground on which it would have fought them.
                    player.snapTo(at.x, at.y, at.z - 34);
                })
                .thenWaitUntil(() -> {
                    double away = raids.standing(player).getFirst().distanceTo(player);
                    ctx.assertTrue(away < 12, "it is still " + Math.round(away) + " blocks away");
                })
                .thenExecute(() -> {
                    raids.callOff(player);
                    level.getServer().getPlayerList().remove(player);
                    floor.forEach(block -> level.setBlockAndUpdate(block, Blocks.AIR.defaultBlockState()));
                })
                .thenSucceed();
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

    /** Decision 0102: lightning does not hold a boss, but it adds to its gauge. */
    @GameTest(maxTicks = 200)
    public void lightningFillsTheGaugeOfABoss(GameTestHelper ctx) {
        Fight fight = new Fight(ctx, 255);
        fight.join(4);
        fight.eachTick(() -> {
            if (fight.boss.gauge() == 0) fight.boss.shock(12, 15);
            else {
                ctx.assertTrue(fight.boss.gauge() == 15, "15 of it, is " + fight.boss.gauge());
                fight.leave();
            }
        });
    }
}
