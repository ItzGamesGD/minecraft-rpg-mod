package dev.itzgamesgd.rpgmod.gametest.combat;

import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.combat.skill.Skills;
import dev.itzgamesgd.rpgmod.combat.status.Status;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ChunkPos;

/** What the tests for the skills of runes stand on. */
abstract class RuneSkills {
    /** The game puts its tests in rows this far apart, and these skills reach farther: into the mobs of the rows behind. */
    private static final int ROW = 17;
    private static final int LEVELS = 4;

    /** So every row has a level of its own, over all other tests. */
    private static int height(GameTestHelper ctx) {
        return 240 + 15 * Math.floorMod(Math.floorDiv(ctx.absolutePos(BlockPos.ZERO).getZ(), ROW), LEVELS);
    }

    /** Looks towards +z, hits for 10, and stands where no mob of another test comes. */
    static ServerPlayer swordsman(GameTestHelper ctx, String rune) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        MinecraftServer server = ctx.getLevel().getServer();
        player.getInventory().clearContent();
        PlayerProfiles.of(server).reset(player.getUUID());
        ClassSelection.give(player, ClassSelection.current().choice().choose(server, player.getUUID(), "swordsman").kit());
        // The knight of the yard teaches the first skill in the story (decision 0111).
        PlayerProfiles.of(server).update(player.getUUID(), p -> p.withUnlock("first_skill"));
        GearModule.smithing().set(player, new WeaponState(1, 0, false));
        BlockPos at = ctx.absolutePos(new BlockPos(3, height(ctx), 3));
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
    static void swings(GameTestHelper ctx, ServerPlayer player) {
        ctx.onEachTick(() -> {
            player.doTick();
            var attack = player.getAttribute(Attributes.ATTACK_DAMAGE);
            attack.setBaseValue(attack.getBaseValue() + 10 - attack.getValue());
        });
    }

    static void strike(ServerPlayer player, Mob target) {
        player.attack(target);
        player.resetAttackStrengthTicker();
    }

    /** One that takes much and does not budge. */
    static <T extends Mob> T still(GameTestHelper ctx, ServerPlayer player, EntityType<T> type, double dx, double dz) {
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

    static Mob creeper(GameTestHelper ctx, ServerPlayer player, double dx, double dz) {
        return still(ctx, player, EntityTypes.CREEPER, dx, dz);
    }

    /** For tests that reach out of their own place: once things move in all chunks this near, which nobody else sees to at the edge of all tests. It can take a hundred ticks. */
    static GameTestSequence awake(GameTestHelper ctx, ServerPlayer player, int blocks) {
        BlockPos at = player.blockPosition();
        List<ChunkPos> around = ChunkPos.rangeClosed(ChunkPos.containing(at.offset(-blocks, 0, -blocks)), ChunkPos.containing(at.offset(blocks, 0, blocks))).toList();
        around.forEach(chunk -> ctx.getLevel().setChunkForced(chunk.x(), chunk.z(), true));
        return ctx.startSequence().thenWaitUntil(() -> around.forEach(chunk -> ctx.assertTrue(ctx.getLevel().areEntitiesActuallyLoadedAndTicking(chunk), "nothing moves yet in " + chunk)));
    }

    static double lost(Mob mob) {
        return mob.getMaxHealth() - mob.getHealth();
    }

    static void lost(GameTestHelper ctx, Mob mob, double expected, String why) {
        ctx.assertTrue(Math.abs(lost(mob) - expected) < 0.02, why + ": " + expected + ", lost " + lost(mob));
    }

    static void press(GameTestHelper ctx, ServerPlayer player, int slot) {
        Status.current().vitals().setMana(player, 200);
        Skills.Outcome outcome = Skills.current().press(player, slot);
        ctx.assertTrue(outcome == Skills.Outcome.CAST, "skill " + (slot + 1) + " is cast, but " + outcome);
    }

    static void again(GameTestHelper ctx, ServerPlayer player, int slot) {
        MinecraftServer server = ctx.getLevel().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "rpgmod skills reset " + player.getScoreboardName());
        press(ctx, player, slot);
    }

    static void leave(GameTestHelper ctx, ServerPlayer player, Mob... mobs) {
        for (Mob mob : mobs) mob.discard();
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }
}
