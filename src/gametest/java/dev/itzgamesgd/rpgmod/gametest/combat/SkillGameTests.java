package dev.itzgamesgd.rpgmod.gametest.combat;

import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.combat.skill.SkillBar;
import dev.itzgamesgd.rpgmod.combat.skill.Skills;
import dev.itzgamesgd.rpgmod.combat.skill.SkillsView;
import dev.itzgamesgd.rpgmod.combat.status.Status;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/** Decision 0049: what a press needs, whom a skill hits, and what points do. Moving the player is the client's; {@code skillview} looks at that. */
public final class SkillGameTests {
    private static final int DASH = 0;
    private static final int AREA = 1;
    /** Long enough for either skill to be over. */
    private static final int OVER = 12;

    /** A swordsman of this level who looks towards +z and hits for 10, so high up that the mobs of other tests do not come. */
    private static ServerPlayer swordsman(GameTestHelper ctx, int level) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        MinecraftServer server = ctx.getLevel().getServer();
        player.getInventory().clearContent();
        PlayerProfiles.of(server).reset(player.getUUID());
        ClassSelection.give(player, ClassSelection.current().choice().choose(server, player.getUUID(), "swordsman").kit());
        // Above every arena of the boss tests, whose bosses and walls would be in the way.
        BlockPos at = ctx.absolutePos(new BlockPos(3, 220, 3));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.setNoGravity(true);
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                "rpgmod level set " + player.getScoreboardName() + " " + level);
        var attack = player.getAttribute(Attributes.ATTACK_DAMAGE);
        attack.setBaseValue(attack.getBaseValue() + 10 - attack.getValue());
        return player;
    }

    private static Mob still(GameTestHelper ctx, ServerPlayer player, EntityType<? extends Mob> type, double dx, double dz) {
        Mob mob = type.create(ctx.getLevel(), EntitySpawnReason.COMMAND);
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.snapTo(player.getX() + dx, player.getY(), player.getZ() + dz, 0, 0);
        ctx.getLevel().addFreshEntity(mob);
        return mob;
    }

    private static double lost(Mob mob) {
        return mob.getMaxHealth() - mob.getHealth();
    }

    private static void leave(GameTestHelper ctx, ServerPlayer player, Mob... mobs) {
        for (Mob mob : mobs) mob.discard();
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    @GameTest
    public void theAreaSlashHitsEveryEnemyAroundOnce(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, 3);
        Mob ahead = still(ctx, player, EntityTypes.CREEPER, 0, 3);
        Mob behind = still(ctx, player, EntityTypes.CREEPER, 0, -3);
        Mob far = still(ctx, player, EntityTypes.CREEPER, 5, 0);
        Mob cow = still(ctx, player, EntityTypes.COW, 2, 0);
        int mana = Status.current().vitals().mana(player);
        ctx.assertTrue(Skills.current().press(player, AREA) == Skills.Outcome.CAST, "level 3 has the area slash");
        int left = Status.current().vitals().mana(player);
        ctx.assertTrue(mana - left == 30, "it costs 30 mana, cost " + (mana - left));
        ctx.assertTrue(Skills.current().press(player, DASH) == Skills.Outcome.NOT_NOW, "one skill at a time");
        ctx.assertTrue(lost(ahead) == 0, "the blow comes after the swing");
        ctx.runAfterDelay(OVER, () -> {
            for (Mob hit : new Mob[] {ahead, behind}) ctx.assertTrue(Math.abs(lost(hit) - 12) < 0.01, "1.2 times 10 is 12, lost " + lost(hit));
            ctx.assertTrue(lost(far) == 0, "5 away is too far");
            ctx.assertTrue(lost(cow) == 0, "a cow is no enemy");
            ctx.assertTrue(Skills.current().press(player, AREA) == Skills.Outcome.COOLING_DOWN, "it has to cool down");
            SkillBar.Slot shown = Skills.current().bar(player).orElseThrow().slots().get(AREA);
            ctx.assertTrue(shown.readyAt() > player.level().getGameTime(), "and the bar says until when");
            leave(ctx, player, ahead, behind, far, cow);
        });
    }

    @GameTest
    public void theDashHitsWhoeverIsInTheWayOnce(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, 1);
        Mob ahead = still(ctx, player, EntityTypes.CREEPER, 0.3, 1.5);
        Mob behind = still(ctx, player, EntityTypes.CREEPER, 0, -1.7);
        ahead.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 1);
        ctx.assertTrue(Skills.current().press(player, DASH) == Skills.Outcome.CAST, "the first skill is there from the beginning");
        ctx.runAfterDelay(OVER, () -> {
            ctx.assertTrue(Math.abs(lost(ahead) - 16) < 0.01, "15 right after a blow of 1, lost " + lost(ahead));
            ctx.assertTrue(lost(behind) == 0, "nobody behind is hit");
            ctx.assertTrue(player.getAttribute(Attributes.STEP_HEIGHT).getModifiers().isEmpty(), "the long stride ends with the dash");
            leave(ctx, player, ahead, behind);
        });
    }

    @GameTest
    public void aPressSaysWhatIsMissing(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, 1);
        Skills skills = Skills.current();
        ctx.assertTrue(skills.press(player, AREA) == Skills.Outcome.CLOSED, "the second opens at level 3");
        ctx.assertTrue(skills.press(player, 2) == Skills.Outcome.NO_SKILL && skills.press(player, -1) == Skills.Outcome.NO_SKILL, "there is no third yet");
        Status.current().vitals().setMana(player, 5);
        ctx.assertTrue(skills.press(player, DASH) == Skills.Outcome.NO_MANA, "5 mana is not enough");
        ctx.assertTrue(Status.current().vitals().mana(player) == 5, "and stays");
        Status.current().vitals().setMana(player, 100);
        ItemStack weapon = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        ctx.assertTrue(skills.press(player, DASH) == Skills.Outcome.NO_WEAPON, "it takes the class weapon");
        player.setItemInHand(InteractionHand.MAIN_HAND, weapon);
        ctx.assertTrue(skills.press(player, DASH) == Skills.Outcome.CAST, "with everything there it works");
        leave(ctx, player);
    }

    @GameTest
    public void pointsGoIntoASlotAndMakeItStronger(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, 3);
        Skills skills = Skills.current();
        double before = skills.view(player, 10).slots().get(DASH).damage();
        for (int i = 0; i < 3; i++) Status.current().screen().handler().handle(player, Status.SPEND_SKILL, "0");
        Status.current().screen().handler().handle(player, Status.SPEND_SKILL, "x");
        SkillsView view = skills.view(player, 10);
        ctx.assertTrue(view.points() == 0 && view.slots().get(DASH).points() == 2, "two points at level 3 and no more, is " + view);
        ctx.assertTrue(Math.abs(view.slots().get(DASH).damage() - before * 1.2) < 0.001, "a tenth more for each, is " + view);
        Mob ahead = still(ctx, player, EntityTypes.RAVAGER, 0, 2);
        skills.press(player, DASH);
        ctx.runAfterDelay(OVER, () -> {
            ctx.assertTrue(Math.abs(lost(ahead) - 18) < 0.01, "15 and a fifth more, lost " + lost(ahead));
            leave(ctx, player, ahead);
        });
    }
}
