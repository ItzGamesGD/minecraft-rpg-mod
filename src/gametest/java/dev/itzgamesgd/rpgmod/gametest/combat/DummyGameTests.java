package dev.itzgamesgd.rpgmod.gametest.combat;

import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.combat.dummy.Dummies;
import dev.itzgamesgd.rpgmod.combat.dummy.TrainingDummy;
import dev.itzgamesgd.rpgmod.combat.skill.Skills;
import dev.itzgamesgd.rpgmod.core.event.MobKilled;
import dev.itzgamesgd.rpgmod.core.event.RpgEvents;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Decision 0063: a straw man takes every blow, shows it to whoever dealt it, and stays. */
public final class DummyGameTests {
    private static final List<UUID> KILLERS = new CopyOnWriteArrayList<>();

    static {
        RpgEvents.listen(MobKilled.class, e -> KILLERS.add(e.player().getUUID()));
    }

    /** A straw man of blocks as the town has them, high up on his own. */
    private static BlockPos build(GameTestHelper ctx, int floor) {
        BlockPos feet = ctx.absolutePos(new BlockPos(3, floor, 3));
        Block[] parts = {Blocks.DARK_OAK_FENCE, Blocks.HAY_BLOCK, Blocks.CARVED_PUMPKIN};
        for (int i = 0; i < parts.length; i++) ctx.getLevel().setBlockAndUpdate(feet.above(i), parts[i].defaultBlockState());
        return feet;
    }

    private static List<TrainingDummy> around(GameTestHelper ctx, BlockPos feet) {
        return ctx.getLevel().getEntitiesOfClass(TrainingDummy.class, new AABB(feet).inflate(1, 3, 1));
    }

    private static void clear(GameTestHelper ctx, BlockPos feet, ServerPlayer... players) {
        for (int i = 0; i < 3; i++) ctx.getLevel().setBlockAndUpdate(feet.above(i), Blocks.AIR.defaultBlockState());
        around(ctx, feet).forEach(TrainingDummy::discard);
        for (ServerPlayer player : players) ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    private static ServerPlayer swordsman(GameTestHelper ctx, BlockPos feet, double distance) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        MinecraftServer server = ctx.getLevel().getServer();
        PlayerProfiles.of(server).reset(player.getUUID());
        ClassSelection.give(player, ClassSelection.current().choice().choose(server, player.getUUID(), "swordsman").kit());
        // The knight of the yard teaches the first skill in the story (decision 0111).
        PlayerProfiles.of(server).update(player.getUUID(), p -> p.withUnlock("first_skill"));
        player.setNoGravity(true);
        player.snapTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5 - distance, 0, 0);
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "rpgmod level set " + player.getScoreboardName() + " 3");
        return player;
    }

    @GameTest
    public void thereIsOneWhereStrawStandsAndNoneElsewhere(GameTestHelper ctx) {
        BlockPos feet = build(ctx, 60);
        for (int i = 0; i < 3; i++) Dummies.current().ensure(ctx.getLevel(), feet);
        ctx.assertTrue(around(ctx, feet).size() == 1, "one, not " + around(ctx, feet).size());
        ctx.getLevel().setBlockAndUpdate(feet.above(), Blocks.AIR.defaultBlockState());
        Dummies.current().ensure(ctx.getLevel(), feet);
        ctx.assertTrue(around(ctx, feet).isEmpty(), "none without straw");
        clear(ctx, feet);
    }

    @GameTest(maxTicks = 100)
    public void blowsAreCountedForWhoeverDealsThem(GameTestHelper ctx) {
        BlockPos feet = build(ctx, 70);
        Dummies.current().ensure(ctx.getLevel(), feet);
        TrainingDummy dummy = around(ctx, feet).getFirst();
        ServerPlayer player = swordsman(ctx, feet, 2);
        ServerPlayer other = swordsman(ctx, feet, 2);
        dummy.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 7);
        ctx.assertTrue(Math.abs(Dummies.current().dealt(player) - 7) < 0.01, "7 damage counts 7, not " + Dummies.current().dealt(player));
        ctx.assertTrue(Dummies.current().numbers(player).size() == 1 && Dummies.current().numbers(other).isEmpty(), "one number, for the one who struck");
        ctx.assertTrue(Dummies.current().numbers(player).getFirst().broadcastToPlayer(player) && !Dummies.current().numbers(player).getFirst().broadcastToPlayer(other), "nobody else sees it");
        ctx.runAfterDelay(25, () -> {
            ctx.assertTrue(Dummies.current().numbers(player).isEmpty(), "it is gone again");
            dummy.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 100000);
            ctx.assertTrue(dummy.isAlive() && dummy.getHealth() == dummy.getMaxHealth(), "nothing fells him");
            ctx.assertTrue(!KILLERS.contains(player.getUUID()), "and he is nobody's kill");
            clear(ctx, feet, player, other);
        });
    }

    @GameTest(maxTicks = 100)
    public void aSkillReachesHimThroughHisOwnStraw(GameTestHelper ctx) {
        BlockPos feet = build(ctx, 80);
        Dummies.current().ensure(ctx.getLevel(), feet);
        ServerPlayer player = swordsman(ctx, feet, 2);
        ctx.assertTrue(Skills.current().press(player, 1) == Skills.Outcome.CAST, "the sweep is cast");
        ctx.runAfterDelay(15, () -> {
            ctx.assertTrue(Dummies.current().dealt(player) > 0, "and hits him");
            ctx.assertTrue(PlayerProfiles.of(ctx.getLevel().getServer()).get(player.getUUID()).unlocks().contains(Skills.ON_DUMMY), "which the knight's lesson waits for");
            clear(ctx, feet, player);
        });
    }

    @GameTest(maxTicks = 100)
    public void theFireOfARuneCountsToo(GameTestHelper ctx) {
        BlockPos feet = build(ctx, 90);
        Dummies.current().ensure(ctx.getLevel(), feet);
        ServerPlayer player = swordsman(ctx, feet, 2);
        GearModule.runes().give(player, "fire_1");
        GearModule.runes().wear(player, "fire_1");
        ctx.assertTrue(Skills.current().press(player, 1) == Skills.Outcome.CAST, "the burning area slash is cast");
        double[] blow = {0};
        ctx.runAfterDelay(12, () -> blow[0] = Dummies.current().dealt(player));
        ctx.runAfterDelay(75, () -> {
            ctx.assertTrue(blow[0] > 0, "the slash hits");
            ctx.assertTrue(Dummies.current().dealt(player) > blow[0] + 0.5, "and the fire goes on, from " + blow[0] + " to " + Dummies.current().dealt(player));
            clear(ctx, feet, player);
        });
    }
}
