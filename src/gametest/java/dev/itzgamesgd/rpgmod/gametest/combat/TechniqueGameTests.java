package dev.itzgamesgd.rpgmod.gametest.combat;

import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.combat.skill.Techniques;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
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

/** Decision 0073: what the sword does by itself at +3, +6 and +10. Each on a height of its own. */
public final class TechniqueGameTests {
    /** Longer than the sword takes to recharge. */
    private static final int APART = 14;

    /** Looks towards +z and hits for 10. */
    private static ServerPlayer swordsman(GameTestHelper ctx, int height, int level) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        MinecraftServer server = ctx.getLevel().getServer();
        player.getInventory().clearContent();
        PlayerProfiles.of(server).reset(player.getUUID());
        ClassSelection.give(player, ClassSelection.current().choice().choose(server, player.getUUID(), "swordsman").kit());
        GearModule.smithing().set(player, new WeaponState(level, false));
        BlockPos at = ctx.absolutePos(new BlockPos(3, height, 3));
        // The wave goes along the ground.
        for (BlockPos floor : BlockPos.betweenClosed(at.offset(-3, -1, -3), at.offset(3, -1, 14))) ctx.getLevel().setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.setNoGravity(true);
        // Nobody is connected, so nothing else recharges the sword.
        ctx.onEachTick(player::doTick);
        return player;
    }

    /** Once the item in hand counts, which takes a tick. */
    private static void hitsForTen(ServerPlayer player) {
        var attack = player.getAttribute(Attributes.ATTACK_DAMAGE);
        attack.setBaseValue(attack.getBaseValue() + 10 - attack.getValue());
    }

    private static Mob still(GameTestHelper ctx, ServerPlayer player, EntityType<? extends Mob> type, double dx, double dz) {
        Mob mob = type.create(ctx.getLevel(), EntitySpawnReason.COMMAND);
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.snapTo(player.getX() + dx, player.getY(), player.getZ() + dz, 0, 0);
        ctx.getLevel().addFreshEntity(mob);
        return mob;
    }

    private static float lost(Mob mob) {
        return mob.getMaxHealth() - mob.getHealth();
    }

    /** As a click does it: the attack if it meets somebody, and the swing in any case. */
    private static void strike(ServerPlayer player, Mob target) {
        if (target != null) player.attack(target);
        Techniques.current().struck(player);
        player.resetAttackStrengthTicker();
    }

    /** Decision 0083: what has been heard of the player's blows since the last time, in the order of the alphabet. */
    private static void heard(GameTestHelper ctx, ServerPlayer player, String... sounds) {
        List<String> heard = SurvivalPlayer.heard(player).stream().filter(sound -> sound.startsWith("rpgmod:combat.") || sound.contains("player.attack"))
                .map(sound -> sound.replace("rpgmod:combat.", "")).sorted().toList();
        ctx.assertTrue(heard.equals(List.of(sounds)), "should sound like " + List.of(sounds) + ", was " + heard);
    }

    private static void leave(GameTestHelper ctx, ServerPlayer player, Mob... mobs) {
        for (Mob mob : mobs) mob.discard();
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    @GameTest(maxTicks = 200)
    public void everyThirdStrikeCutsWide(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, 120, 3);
        Mob ahead = still(ctx, player, EntityTypes.RAVAGER, 0, 3);
        Mob beside = still(ctx, player, EntityTypes.CREEPER, 3.2, 0.8);
        Mob behind = still(ctx, player, EntityTypes.CREEPER, 0, -2.5);
        Mob far = still(ctx, player, EntityTypes.CREEPER, 0, 9);
        ctx.runAfterDelay(20, () -> hitsForTen(player));
        // Two into the air count as well.
        ctx.runAfterDelay(20 + APART, () -> strike(player, null));
        ctx.runAfterDelay(20 + 2 * APART, () -> strike(player, null));
        ctx.runAfterDelay(19 + 3 * APART, () -> {
            ctx.assertTrue(lost(beside) == 0, "two strikes are not three, lost " + lost(beside));
            heard(ctx, player, "swing", "swing");
        });
        ctx.runAfterDelay(20 + 3 * APART, () -> strike(player, ahead));
        ctx.runAfterDelay(35 + 3 * APART, () -> {
            ctx.assertTrue(Math.abs(lost(ahead) - 10) < 0.6, "whoever was struck is not hit a second time, lost " + lost(ahead));
            ctx.assertTrue(lost(beside) >= 10, "whoever stands beside is cut, lost " + lost(beside));
            ctx.assertTrue(lost(behind) == 0 && lost(far) == 0, "nobody behind and nobody far away at +3");
            // Half of all a creeper has is a strong blow, a tenth of a ravager's is not.
            heard(ctx, player, "hit", "hit_heavy", "swing_heavy", "swing_heavy");
            leave(ctx, player, ahead, beside, behind, far);
        });
    }

    @GameTest(maxTicks = 200)
    public void wildClicksAndLongRestsDoNotCount(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, 140, 3);
        Mob beside = still(ctx, player, EntityTypes.CREEPER, 2.5, 1);
        ctx.runAfterDelay(30, () -> {
            for (int i = 0; i < 9; i++) strike(player, null);
        });
        ctx.runAfterDelay(30 + APART, () -> strike(player, null));
        // The third, but long after the second.
        ctx.runAfterDelay(100 + APART, () -> strike(player, null));
        ctx.runAfterDelay(115 + APART, () -> {
            ctx.assertTrue(lost(beside) == 0, "nobody is cut, lost " + lost(beside));
            leave(ctx, player, beside);
        });
    }

    @GameTest(maxTicks = 200)
    public void atPlusSixAWaveFliesUpToAWall(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, 160, 6);
        BlockPos at = player.blockPosition();
        // A step in the ground, which it takes, and a wall.
        for (int x = -3; x <= 3; x++) {
            for (int z = 5; z <= 7; z++) ctx.getLevel().setBlockAndUpdate(at.offset(x, 0, z), Blocks.STONE.defaultBlockState());
            for (int y = 0; y <= 3; y++) ctx.getLevel().setBlockAndUpdate(at.offset(x, y, 9), Blocks.STONE.defaultBlockState());
        }
        Mob near = still(ctx, player, EntityTypes.RAVAGER, 0, 3);
        Mob onTheStep = still(ctx, player, EntityTypes.CREEPER, 0, 6.5);
        onTheStep.snapTo(onTheStep.getX(), onTheStep.getY() + 1, onTheStep.getZ());
        Mob hidden = still(ctx, player, EntityTypes.CREEPER, 0, 11);
        ctx.runAfterDelay(20, () -> hitsForTen(player));
        for (int i = 1; i <= 3; i++) ctx.runAfterDelay(20 + i * APART, () -> strike(player, null));
        ctx.runAfterDelay(40 + 3 * APART, () -> {
            ctx.assertTrue(Math.abs(lost(near) - 10) < 0.01, "the slash or the wave, not both, lost " + lost(near));
            ctx.assertTrue(Math.abs(lost(onTheStep) - 8) < 0.01, "0.8 times 10 far away, lost " + lost(onTheStep));
            ctx.assertTrue(lost(hidden) == 0, "not through the wall, lost " + lost(hidden));
            leave(ctx, player, near, onTheStep, hidden);
        });
    }

    /** Decision 0079: a wave for every swing at the air would be a bow without arrows. */
    @GameTest(maxTicks = 200)
    public void aThirdStrikeIntoTheAirSendsNoWave(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, 200, 6);
        Mob far = still(ctx, player, EntityTypes.RAVAGER, 0, 7);
        ctx.runAfterDelay(20, () -> hitsForTen(player));
        for (int i = 1; i <= 6; i++) ctx.runAfterDelay(20 + i * APART, () -> strike(player, null));
        ctx.runAfterDelay(40 + 6 * APART, () -> {
            ctx.assertTrue(lost(far) == 0, "nobody was hit, so nothing flies, lost " + lost(far));
            leave(ctx, player, far);
        });
    }

    @GameTest(maxTicks = 100)
    public void aCrowdIsHeardAsAFew(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, 220, 3);
        Mob[] crowd = new Mob[6];
        for (int i = 0; i < crowd.length; i++) crowd[i] = still(ctx, player, EntityTypes.CREEPER, 2.6 * Math.cos(Math.PI * (i + 0.5) / 6), 2.6 * Math.sin(Math.PI * (i + 0.5) / 6));
        ctx.runAfterDelay(20, () -> hitsForTen(player));
        for (int i = 1; i <= 3; i++) ctx.runAfterDelay(20 + i * APART, () -> strike(player, null));
        ctx.runAfterDelay(26 + 3 * APART, () -> {
            for (Mob mob : crowd) ctx.assertTrue(lost(mob) >= 10, "all of them are cut, lost " + lost(mob));
            heard(ctx, player, "hit_heavy", "hit_heavy", "hit_heavy", "swing", "swing", "swing_heavy", "swing_heavy");
            leave(ctx, player, crowd);
        });
    }

    @GameTest(maxTicks = 100)
    public void atPlusTenTheLastBlowIsStronger(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, 180, 10);
        Mob weak = still(ctx, player, EntityTypes.RAVAGER, 0, 3);
        Mob hurt = still(ctx, player, EntityTypes.RAVAGER, 0, -3);
        for (Mob mob : new Mob[] {weak, hurt}) mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        weak.setHealth(100);
        hurt.setHealth(110);
        ctx.runAfterDelay(20, () -> hitsForTen(player));
        ctx.runAfterDelay(40, () -> strike(player, hurt));
        ctx.runAfterDelay(40 + APART, () -> strike(player, weak));
        ctx.runAfterDelay(42 + APART, () -> {
            ctx.assertTrue(110 - hurt.getHealth() < 12, "11% is too much, lost " + (110 - hurt.getHealth()));
            ctx.assertTrue(Math.abs(100 - weak.getHealth() - 30) < 2, "three times 10 at 10%, lost " + (100 - weak.getHealth()));
            ctx.assertTrue(player.getAttribute(Attributes.ATTACK_DAMAGE).getValue() < 11, "the next blow is as strong as ever, " + player.getAttribute(Attributes.ATTACK_DAMAGE).getValue());
            heard(ctx, player, "finisher", "hit", "swing", "swing");
            leave(ctx, player, weak, hurt);
        });
    }
}
