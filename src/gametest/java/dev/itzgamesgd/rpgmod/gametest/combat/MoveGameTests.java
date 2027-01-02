package dev.itzgamesgd.rpgmod.gametest.combat;

import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.combat.moves.CombatMoves;
import dev.itzgamesgd.rpgmod.combat.moves.MoveLessons;
import dev.itzgamesgd.rpgmod.combat.moves.MovePress;
import dev.itzgamesgd.rpgmod.core.event.PlaceEntered;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.interact.Interactions;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;

/** Decision 0034: dodge and parry against real blows, in the numbers of the content files. */
public final class MoveGameTests {
    private static final MovePress DODGE = new MovePress(false, 0, 0);
    private static final MovePress PARRY = new MovePress(true, 0, 0);

    private static ServerPlayer player(GameTestHelper ctx, boolean unlocked) {
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) ctx.setBlock(x, 1, z, Blocks.STONE);
        }
        ServerPlayer player = SurvivalPlayer.join(ctx);
        player.getInventory().clearContent();
        PlayerProfiles profiles = PlayerProfiles.of(ctx.getLevel().getServer());
        profiles.reset(player.getUUID());
        if (unlocked) profiles.update(player.getUUID(), p -> p.withUnlock(MoveLessons.MOVES));
        BlockPos at = ctx.absolutePos(new BlockPos(3, 2, 5));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180, 0);
        player.setOnGround(true);
        player.setHealth(20);
        return player;
    }

    private static PlayerProfile profile(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID());
    }

    private static Goblin goblin(GameTestHelper ctx, Goblin.Kind kind, ServerPlayer target) {
        Goblin goblin = ctx.spawn(Goblins.type(kind), new BlockPos(3, 2, 3));
        goblin.setPersistenceRequired();
        goblin.keepPlain();
        goblin.setTarget(target);
        return goblin;
    }

    private static void leave(GameTestHelper ctx, ServerPlayer player, Goblin goblin) {
        goblin.discard();
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    /** Runs {@code atBlow} on the tick the goblin's first swing has come down, after pressing {@code early} ticks before. */
    private static void swing(GameTestHelper ctx, Goblin.Kind kind, boolean unlocked, MovePress press, int early, java.util.function.BiConsumer<ServerPlayer, Goblin> atBlow) {
        ServerPlayer player = player(ctx, unlocked);
        Goblin goblin = goblin(ctx, kind, player);
        int[] winding = {0};
        boolean[] over = {false};
        ctx.onEachTick(() -> {
            if (over[0]) return;
            player.setOnGround(true);
            if (goblin.windingUp()) {
                winding[0]++;
                // The wind-up shows strike - 1 ticks; the blow falls on the next.
                if (press != null && winding[0] == goblin.strikeTicks() - early) CombatMoves.current().press(player, press);
            } else if (winding[0] > 0) {
                over[0] = true;
                atBlow.accept(player, goblin);
            }
        });
    }

    private static void unanswered(GameTestHelper ctx, Goblin.Kind kind) {
        swing(ctx, kind, true, null, 0, (player, goblin) -> {
            ctx.assertTrue(player.getHealth() < 20, "standing still should hurt, health " + player.getHealth());
            leave(ctx, player, goblin);
        });
    }

    private static void dodged(GameTestHelper ctx, Goblin.Kind kind) {
        swing(ctx, kind, true, DODGE, 4, (player, goblin) -> {
            ctx.assertTrue(player.getHealth() == 20, "the blow should go through the dodge, health " + player.getHealth());
            ctx.assertTrue(CombatMoves.current().counterOpen(player), "a dodged blow should open the counter");
            ctx.assertTrue(!goblin.staggered(), "a dodge alone does not stagger");
            double attack = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
            double usual = player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE);
            ctx.assertTrue(Math.abs(attack - usual * CombatMoves.current().rules(player).counter().damage()) < 1.0E-6, "the counter hits for " + attack + ", usually " + usual);
            player.attack(goblin);
            ctx.assertTrue(goblin.staggered(), "the counter should stagger it");
            ctx.assertTrue(!CombatMoves.current().counterOpen(player), "there is one counter");
            ctx.assertTrue(player.getAttributeValue(Attributes.ATTACK_DAMAGE) == usual, "after it, blows are as usual");
            leave(ctx, player, goblin);
        });
    }

    private static void parried(GameTestHelper ctx, Goblin.Kind kind) {
        swing(ctx, kind, true, PARRY, 2, (player, goblin) -> {
            ctx.assertTrue(player.getHealth() == 20, "a parried blow does not hurt, health " + player.getHealth());
            ctx.assertTrue(goblin.staggered(), "a parry should stagger");
            goblin.getAttribute(Attributes.ARMOR).setBaseValue(0);
            float before = goblin.getHealth();
            goblin.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 2);
            ctx.assertTrue(Math.abs(before - goblin.getHealth() - 3) < 0.01, "2 damage should count 1.5 times, took " + (before - goblin.getHealth()));
            int ticks = CombatMoves.current().rules(player).parry().staggerTicks();
            double x = goblin.getX();
            ctx.runAfterDelay(ticks - 5, () -> ctx.assertTrue(goblin.staggered() && !goblin.windingUp(), "it should still be reeling"));
            ctx.runAfterDelay(ticks + 5, () -> {
                ctx.assertTrue(!goblin.staggered(), "it should be back on its feet after " + ticks + " ticks");
                ctx.assertTrue(player.getHealth() == 20, "nothing should have hit in the meantime");
                leave(ctx, player, goblin);
            });
        });
    }

    @GameTest(maxTicks = 200)
    public void moveMossearHitsWhoeverStandsStill(GameTestHelper ctx) {
        unanswered(ctx, Goblin.Kind.MOSSEAR);
    }

    @GameTest(maxTicks = 200)
    public void moveOliveearHitsWhoeverStandsStill(GameTestHelper ctx) {
        unanswered(ctx, Goblin.Kind.OLIVEEAR);
    }

    @GameTest(maxTicks = 200)
    public void moveCoinpouchHitsWhoeverStandsStill(GameTestHelper ctx) {
        unanswered(ctx, Goblin.Kind.COINPOUCH);
    }

    @GameTest(maxTicks = 200)
    public void moveMossearCanBeDodged(GameTestHelper ctx) {
        dodged(ctx, Goblin.Kind.MOSSEAR);
    }

    @GameTest(maxTicks = 200)
    public void moveOliveearCanBeDodged(GameTestHelper ctx) {
        dodged(ctx, Goblin.Kind.OLIVEEAR);
    }

    @GameTest(maxTicks = 200)
    public void moveCoinpouchCanBeDodged(GameTestHelper ctx) {
        dodged(ctx, Goblin.Kind.COINPOUCH);
    }

    @GameTest(maxTicks = 300)
    public void moveMossearCanBeParried(GameTestHelper ctx) {
        parried(ctx, Goblin.Kind.MOSSEAR);
    }

    @GameTest(maxTicks = 300)
    public void moveOliveearCanBeParried(GameTestHelper ctx) {
        parried(ctx, Goblin.Kind.OLIVEEAR);
    }

    @GameTest(maxTicks = 300)
    public void moveCoinpouchCanBeParried(GameTestHelper ctx) {
        parried(ctx, Goblin.Kind.COINPOUCH);
    }

    @GameTest(maxTicks = 200)
    public void moveParryTooEarlyDoesNotHelp(GameTestHelper ctx) {
        swing(ctx, Goblin.Kind.COINPOUCH, true, PARRY, 8, (player, goblin) -> {
            ctx.assertTrue(player.getHealth() < 20 && !goblin.staggered(), "a guard raised 8 ticks early is down again, health " + player.getHealth());
            leave(ctx, player, goblin);
        });
    }

    /** Slides out of reach as the real client does, so that the blow meets nobody. */
    @GameTest(maxTicks = 200)
    public void moveSlidingOutOfReachIsADodgeToo(GameTestHelper ctx) {
        ServerPlayer player = player(ctx, true);
        Goblin goblin = goblin(ctx, Goblin.Kind.MOSSEAR, player);
        int[] winding = {0};
        ctx.onEachTick(() -> {
            player.setOnGround(true);
            if (goblin.windingUp() && ++winding[0] == 5) {
                CombatMoves.current().press(player, DODGE);
                player.snapTo(player.getX(), player.getY(), player.getZ() + 3);
            }
        });
        ctx.succeedWhen(() -> {
            ctx.assertTrue(winding[0] >= 5 && CombatMoves.current().counterOpen(player), "the counter should open");
            ctx.assertTrue(player.getHealth() == 20, "health " + player.getHealth());
            goblin.discard();
            ctx.getLevel().getServer().getPlayerList().remove(player);
        });
    }

    @GameTest(maxTicks = 200)
    public void moveKeysDoNothingUntilTheKnightTeachesThem(GameTestHelper ctx) {
        swing(ctx, Goblin.Kind.OLIVEEAR, false, DODGE, 4, (player, goblin) -> {
            ctx.assertTrue(player.getHealth() < 20 && !CombatMoves.current().counterOpen(player), "a locked dodge must not help");
            ctx.assertTrue(!CombatMoves.current().press(player, PARRY), "nor a locked parry");
            // Decision 0111: no place teaches them any more, the knight does, one at a time.
            RpgEvents.post(new PlaceEntered(player, "forest_village"));
            ctx.assertTrue(!MoveLessons.knowsAny(profile(player)), "the village teaches nothing");
            ctx.assertTrue(MoveLessons.learn(player, MoveLessons.DODGE) && !MoveLessons.learn(player, MoveLessons.DODGE), "dodging is taught once");
            ctx.assertTrue(!CombatMoves.current().press(player, PARRY) && !profile(player).unlocks().contains(MoveLessons.MOVES), "parrying is still closed");
            MoveLessons.learn(player, MoveLessons.PARRY);
            ctx.assertTrue(profile(player).unlocks().contains(MoveLessons.MOVES), "with the second both are open");
            ctx.assertTrue(CombatMoves.current().press(player, PARRY), "now the key works");
            leave(ctx, player, goblin);
        });
    }

    @GameTest
    public void moveLessonIsRememberedAndOperatorsCanCloseIt(GameTestHelper ctx) {
        ServerPlayer player = player(ctx, false);
        Runnable ask = () -> Interactions.run(RpgIds.id("move_lesson"), player, () -> true);
        ask.run();
        ctx.assertTrue(!profile(player).unlocks().contains(MoveLessons.LESSON), "there is no lesson before the moves are open");
        Consumer<String> command = text -> ctx.getLevel().getServer().getCommands().performPrefixedCommand(
                ctx.getLevel().getServer().createCommandSourceStack().withSuppressedOutput(), text);
        command.accept("rpgmod moves unlock " + player.getScoreboardName());
        ctx.assertTrue(profile(player).unlocks().contains(MoveLessons.MOVES), "the command opens them");
        ask.run();
        ctx.assertTrue(profile(player).unlocks().contains(MoveLessons.LESSON), "the lesson is remembered");
        command.accept("rpgmod moves lock " + player.getScoreboardName());
        ctx.assertTrue(profile(player).unlocks().isEmpty(), "the command closes both, left " + profile(player).unlocks());
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    /** The doubled blow is one blow, also when it hits another player. */
    @GameTest
    public void moveCounterIsUsedUpOnAnotherPlayer(GameTestHelper ctx) {
        ServerPlayer player = player(ctx, true);
        ServerPlayer other = player(ctx, false);
        var zombie = ctx.spawnWithNoFreeWill(EntityTypes.ZOMBIE, 3, 2, 3);
        CombatMoves.current().press(player, DODGE);
        zombie.doHurtTarget(ctx.getLevel(), player);
        ctx.assertTrue(CombatMoves.current().counterOpen(player), "the dodge should open the counter");
        player.attack(other);
        ctx.assertTrue(other.getHealth() < 20, "the blow should land");
        ctx.assertTrue(!CombatMoves.current().counterOpen(player)
                && player.getAttributeValue(Attributes.ATTACK_DAMAGE) == player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE), "the counter should be used up");
        zombie.discard();
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.getLevel().getServer().getPlayerList().remove(other);
        ctx.succeed();
    }

    /** Any mob's blow can be answered, not only a goblin's; a fall cannot. */
    @GameTest
    public void moveWorksAgainstOtherMobsButNotAgainstAFall(GameTestHelper ctx) {
        ServerPlayer player = player(ctx, true);
        var zombie = ctx.spawnWithNoFreeWill(EntityTypes.ZOMBIE, 3, 2, 3);
        CombatMoves.current().press(player, PARRY);
        zombie.doHurtTarget(ctx.getLevel(), player);
        ctx.assertTrue(player.getHealth() == 20 && zombie.getDeltaMovement().horizontalDistance() > 0.3, "a parried zombie is pushed back");
        CombatMoves.current().press(player, DODGE);
        player.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().fall(), 3);
        ctx.assertTrue(player.getHealth() < 20, "a dodge does not help against a fall");
        zombie.discard();
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }
}
