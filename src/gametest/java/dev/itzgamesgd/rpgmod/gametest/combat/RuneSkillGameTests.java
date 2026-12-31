package dev.itzgamesgd.rpgmod.gametest.combat;

import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.combat.skill.Skills;
import dev.itzgamesgd.rpgmod.combat.status.Status;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;

/** Decision 0102: what the skills of fire and lightning runes do to enemies. */
public final class RuneSkillGameTests {
    /** Looks towards +z, hits for 10, and stands where no mob of another test comes. */
    private static ServerPlayer swordsman(GameTestHelper ctx, String rune) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        MinecraftServer server = ctx.getLevel().getServer();
        player.getInventory().clearContent();
        PlayerProfiles.of(server).reset(player.getUUID());
        ClassSelection.give(player, ClassSelection.current().choice().choose(server, player.getUUID(), "swordsman").kit());
        GearModule.smithing().set(player, new WeaponState(1, 0, false));
        BlockPos at = ctx.absolutePos(new BlockPos(3, 120, 3));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.setNoGravity(true);
        player.getAbilities().invulnerable = true;
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "rpgmod level set " + player.getScoreboardName() + " 5");
        GearModule.runes().give(player, rune);
        GearModule.runes().wear(player, rune);
        var attack = player.getAttribute(Attributes.ATTACK_DAMAGE);
        attack.setBaseValue(attack.getBaseValue() + 10 - attack.getValue());
        return player;
    }

    /** For tests that strike with the sword: nobody is connected, so nothing else recharges it. It goes on hitting for 10. */
    private static void swings(GameTestHelper ctx, ServerPlayer player) {
        ctx.onEachTick(() -> {
            player.doTick();
            var attack = player.getAttribute(Attributes.ATTACK_DAMAGE);
            attack.setBaseValue(attack.getBaseValue() + 10 - attack.getValue());
        });
    }

    private static void strike(ServerPlayer player, Mob target) {
        player.attack(target);
        player.resetAttackStrengthTicker();
    }

    /** One that takes much and does not budge. */
    private static <T extends Mob> T still(GameTestHelper ctx, ServerPlayer player, EntityType<T> type, double dx, double dz) {
        T mob = type.create(ctx.getLevel(), EntitySpawnReason.COMMAND);
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        mob.getAttribute(Attributes.ARMOR).setBaseValue(0);
        mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        mob.setHealth(200);
        mob.snapTo(player.getX() + dx, player.getY(), player.getZ() + dz, 180, 0);
        ctx.getLevel().addFreshEntity(mob);
        return mob;
    }

    private static Mob creeper(GameTestHelper ctx, ServerPlayer player, double dx, double dz) {
        return still(ctx, player, EntityTypes.CREEPER, dx, dz);
    }

    private static double lost(Mob mob) {
        return mob.getMaxHealth() - mob.getHealth();
    }

    private static void lost(GameTestHelper ctx, Mob mob, double expected, String why) {
        ctx.assertTrue(Math.abs(lost(mob) - expected) < 0.02, why + ": " + expected + ", lost " + lost(mob));
    }

    private static void press(GameTestHelper ctx, ServerPlayer player, int slot) {
        Status.current().vitals().setMana(player, 200);
        Skills.Outcome outcome = Skills.current().press(player, slot);
        ctx.assertTrue(outcome == Skills.Outcome.CAST, "skill " + (slot + 1) + " is cast, but " + outcome);
    }

    private static void again(GameTestHelper ctx, ServerPlayer player, int slot) {
        MinecraftServer server = ctx.getLevel().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "rpgmod skills reset " + player.getScoreboardName());
        press(ctx, player, slot);
    }

    private static void leave(GameTestHelper ctx, ServerPlayer player, Mob... mobs) {
        for (Mob mob : mobs) mob.discard();
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    @GameTest(maxTicks = 100)
    public void fireBurnsOn(GameTestHelper ctx) {
        // Rain hurts a blaze, and may fall in the test world at any time.
        ctx.getLevel().getServer().setWeatherParameters(12000, 0, false, false);
        ctx.getLevel().setRainLevel(0);
        ServerPlayer player = swordsman(ctx, "fire_1");
        Mob enemy = creeper(ctx, player, -0.8, 2.5);
        Mob fireproof = still(ctx, player, EntityTypes.BLAZE, 1, 2.5);
        press(ctx, player, 1);
        ctx.runAfterDelay(12, () -> lost(ctx, enemy, 13, "the fan itself, 1.3 times 10"));
        ctx.runAfterDelay(80, () -> {
            lost(ctx, enemy, 19, "and three times 2");
            lost(ctx, fireproof, 13, "a blaze does not burn");
            ctx.assertTrue(Status.current().vitals().fighting(player), "the fire is still the player's blow");
            leave(ctx, player, enemy, fireproof);
        });
    }

    @GameTest(maxTicks = 130)
    public void aHeatedBladeGrowsHotterFourTimes(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "fire_2");
        swings(ctx, player);
        Mob enemy = creeper(ctx, player, 0, 2);
        press(ctx, player, 0);
        double[] more = {6, 7.5, 9, 10.5, 0};
        for (int blow = 0; blow < more.length; blow++) {
            int now = blow;
            // In between the fire that it sets burns on, once a second.
            ctx.runAfterDelay(20 + 16 * blow, () -> {
                double before = lost(enemy);
                strike(player, enemy);
                double own = lost(enemy) - before;
                ctx.assertTrue(own > 9, "the blow itself, " + own);
                ctx.runAfterDelay(3, () -> ctx.assertTrue(Math.abs(lost(enemy) - before - own - more[now]) < 0.02,
                        "blow " + (now + 1) + " burns " + more[now] + " more, but " + (lost(enemy) - before - own)));
            });
        }
        ctx.runAfterDelay(90, () -> {
            // Four blows, and the fire once a second from the first of them on, though each has set it anew.
            ctx.assertTrue(lost(enemy) > 50 + 33 + 5, "it burns all the while, lost " + lost(enemy));
            leave(ctx, player, enemy);
        });
    }

    @GameTest(maxTicks = 160)
    public void fireOnTheGroundSpreadsWhenOneInItIsStruck(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "fire_2");
        Mob struck = creeper(ctx, player, 0, 2.2);
        Mob other = creeper(ctx, player, 1.5, 4);
        Mob outside = creeper(ctx, player, 0, 8);
        Mob cow = still(ctx, player, EntityTypes.COW, -1.5, 3);
        press(ctx, player, 1);
        ctx.runAfterDelay(80, () -> {
            double before = lost(other);
            ctx.assertTrue(before >= 11 + 9 + 6 && before <= 11 + 9 + 8, "the blow, the burning and seven times the ground, lost " + before);
            strike(player, struck);
            ctx.runAfterDelay(3, () -> {
                double more = lost(other) - before;
                ctx.assertTrue(more >= 2.98 && more <= 4.02, "the fire spreads for 3, lost " + more);
            });
        });
        ctx.runAfterDelay(125, () -> {
            double at = lost(other);
            ctx.runAfterDelay(20, () -> {
                lost(ctx, other, at, "it has gone out");
                ctx.assertTrue(lost(outside) == 0 && lost(cow) == 0, "nobody outside it, and no cow");
                leave(ctx, player, struck, other, outside, cow);
            });
        });
    }

    @GameTest(maxTicks = 60)
    public void theFurnaceEruptsAllAround(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "fire_2");
        Mob ahead = creeper(ctx, player, 0, 5);
        Mob behind = creeper(ctx, player, 0, -4);
        Mob far = creeper(ctx, player, 0, 8);
        press(ctx, player, 2);
        ctx.runAfterDelay(15, () -> ctx.assertTrue(lost(ahead) == 0, "first the ground only cracks"));
        ctx.runAfterDelay(21, () -> {
            lost(ctx, ahead, 22, "2.2 times 10 ahead");
            lost(ctx, behind, 22, "and behind");
            ctx.assertTrue(lost(far) == 0, "but not that far");
            leave(ctx, player, ahead, behind, far);
        });
    }

    /** Whoever is shocked drops everything, but nobody is held for good. */
    @GameTest(maxTicks = 160)
    public void lightningHoldsAndThenLetsGo(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "lightning_1");
        Goblin goblin = still(ctx, player, Goblins.type(Goblin.Kind.MOSSEAR), 0, 2.5);
        goblin.setNoAi(false);
        goblin.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        press(ctx, player, 2);
        // Struck at 5 for 26 ticks.
        ctx.runAfterDelay(8, () -> ctx.assertTrue(goblin.staggered(), "the burst holds it"));
        ctx.runAfterDelay(22, () -> again(ctx, player, 2));
        ctx.runAfterDelay(38, () -> ctx.assertTrue(goblin.staggered(), "a second goes on from the first"));
        ctx.runAfterDelay(50, () -> ctx.assertTrue(!goblin.staggered(), "two seconds are the most"));
        ctx.runAfterDelay(55, () -> again(ctx, player, 2));
        ctx.runAfterDelay(65, () -> ctx.assertTrue(!goblin.staggered(), "and after them it stands firm"));
        ctx.runAfterDelay(100, () -> again(ctx, player, 2));
        ctx.runAfterDelay(110, () -> {
            ctx.assertTrue(goblin.staggered(), "but not for good");
            leave(ctx, player, goblin);
        });
    }

    @GameTest(maxTicks = 200)
    public void aChargedSwordSendsLightningFromOneToTheNext(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "lightning_1");
        swings(ctx, player);
        List<Mob> row = new ArrayList<>();
        for (int i = 0; i < 7; i++) row.add(creeper(ctx, player, i % 2 * 0.4, 2 + 3 * i));
        int[] at = new int[row.size()];
        int[] now = {-1};
        ctx.onEachTick(() -> {
            // The far ones may stand in a chunk that comes a little later, and nothing leaps to who is not there yet.
            if (now[0] < 0 && !ctx.getLevel().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(24)).containsAll(row)) return;
            if (now[0] == -1) press(ctx, player, 1);
            now[0]++;
            if (now[0] == 20) strike(player, row.getFirst());
            for (int i = 0; i < at.length; i++) if (at[i] == 0 && lost(row.get(i)) > 0) at[i] = now[0];
            if (now[0] == 28) ctx.assertTrue(at[1] > 0 && at[5] == 0, "it takes its time, was at " + Arrays.toString(at));
            if (now[0] != 60) return;
            for (int i = 1; i <= 5; i++) {
                ctx.assertTrue(at[i] > at[i - 1], "one after the other, was at " + Arrays.toString(at));
                lost(ctx, row.get(i), 8, "0.8 times 10 for number " + i);
            }
            ctx.assertTrue(at[6] == 0, "five leaps and no more");
            leave(ctx, player, row.toArray(Mob[]::new));
        });
    }

    @GameTest(maxTicks = 60)
    public void threeBladesHitOneOnlyOnce(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "lightning_2");
        // They follow the ground.
        List<BlockPos> floor = new ArrayList<>();
        BlockPos.betweenClosed(player.blockPosition().offset(-5, -1, 0), player.blockPosition().offset(5, -1, 11)).forEach(at -> floor.add(at.immutable()));
        floor.forEach(at -> ctx.getLevel().setBlockAndUpdate(at, Blocks.STONE.defaultBlockState()));
        Mob near = creeper(ctx, player, 0, 1.5);
        Mob aside = creeper(ctx, player, 3.2, 7.2);
        press(ctx, player, 1);
        ctx.runAfterDelay(25, () -> {
            floor.forEach(at -> ctx.getLevel().setBlockAndUpdate(at, Blocks.AIR.defaultBlockState()));
            lost(ctx, near, 13, "though all three go through it");
            lost(ctx, aside, 13, "the one to the side meets who is there");
            leave(ctx, player, near, aside);
        });
    }

    @GameTest(maxTicks = 60)
    public void theStormGrowsWithEveryTurn(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "lightning_2");
        Mob near = creeper(ctx, player, 0, -2);
        Mob far = creeper(ctx, player, 0, 5.4);
        press(ctx, player, 2);
        ctx.runAfterDelay(25, () -> {
            lost(ctx, near, 28, "0.8, 0.8 and 1.2");
            lost(ctx, far, 12, "only the last goes that far");
            leave(ctx, player, near, far);
        });
    }

    @GameTest(maxTicks = 60)
    public void twoFlashesMeetOneEnemy(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, "lightning_2");
        Mob looked = creeper(ctx, player, 0, 2);
        Mob beside = creeper(ctx, player, 1.6, 1.8);
        press(ctx, player, 0);
        ctx.runAfterDelay(20, () -> {
            lost(ctx, looked, 24, "1.1 and 1.3");
            ctx.assertTrue(lost(beside) == 0, "and nobody else, lost " + lost(beside));
            leave(ctx, player, looked, beside);
        });
    }
}
