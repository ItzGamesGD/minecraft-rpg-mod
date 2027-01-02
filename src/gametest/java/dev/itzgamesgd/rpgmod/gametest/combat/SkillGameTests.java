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
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/** Decisions 0049 and 0101: what a press needs, whom a skill hits, and what points do. Moving the player is the client's; {@code skillview} looks at that. */
public final class SkillGameTests {
    private static final int LEAP = 0;
    private static final int SWEEP = 1;
    private static final int SKY = 2;
    /** Long enough for the first two to be over. */
    private static final int OVER = 12;

    /** A swordsman of this level who looks towards +z and hits for 10, so high up that the mobs of other tests do not come. */
    private static ServerPlayer swordsman(GameTestHelper ctx, int level) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        MinecraftServer server = ctx.getLevel().getServer();
        player.getInventory().clearContent();
        PlayerProfiles.of(server).reset(player.getUUID());
        ClassSelection.give(player, ClassSelection.current().choice().choose(server, player.getUUID(), "swordsman").kit());
        // The knight of the yard teaches the first skill in the story (decision 0111).
        PlayerProfiles.of(server).update(player.getUUID(), p -> p.withUnlock("first_skill"));
        BlockPos at = ctx.absolutePos(new BlockPos(3, 80, 3));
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
    public void theSweepHitsEveryEnemyAheadOnce(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, 3);
        Mob ahead = still(ctx, player, EntityTypes.CREEPER, 0, 3);
        Mob aside = still(ctx, player, EntityTypes.CREEPER, 2.6, 1.6);
        Mob behind = still(ctx, player, EntityTypes.CREEPER, 0, -3);
        Mob far = still(ctx, player, EntityTypes.CREEPER, 0, 6);
        Mob cow = still(ctx, player, EntityTypes.COW, -2, 1);
        int mana = Status.current().vitals().mana(player);
        ctx.assertTrue(Skills.current().press(player, SWEEP) == Skills.Outcome.CAST, "level 3 has the sweep");
        int left = Status.current().vitals().mana(player);
        ctx.assertTrue(mana - left == 28, "it costs 28 mana, cost " + (mana - left));
        ctx.assertTrue(Skills.current().press(player, LEAP) == Skills.Outcome.NOT_NOW, "one skill at a time");
        ctx.assertTrue(lost(ahead) == 0, "the blow comes after the swing");
        ctx.runAfterDelay(OVER, () -> {
            for (Mob hit : new Mob[] {ahead, aside}) ctx.assertTrue(Math.abs(lost(hit) - 12) < 0.01, "1.2 times 10 is 12, lost " + lost(hit));
            ctx.assertTrue(lost(far) == 0 && lost(behind) == 0, "neither who is too far nor who is behind");
            ctx.assertTrue(lost(cow) == 0, "a cow is no enemy");
            ctx.assertTrue(Skills.current().press(player, SWEEP) == Skills.Outcome.COOLING_DOWN, "it has to cool down");
            SkillBar.Slot shown = Skills.current().bar(player).orElseThrow().slots().get(SWEEP);
            ctx.assertTrue(shown.readyAt() > player.level().getGameTime(), "and the bar says until when");
            leave(ctx, player, ahead, aside, behind, far, cow);
        });
    }

    @GameTest
    public void theLeapStrikesOnlyWhomItWasAt(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, 1);
        // The other one is nearer, but not where the player looks.
        Mob looked = still(ctx, player, EntityTypes.CREEPER, 0, 2.2);
        Mob nearer = still(ctx, player, EntityTypes.CREEPER, 1.5, 0.9);
        looked.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().playerAttack(player), 1);
        ctx.assertTrue(Skills.current().press(player, LEAP) == Skills.Outcome.CAST, "the first skill is there from the beginning");
        ctx.runAfterDelay(OVER, () -> {
            ctx.assertTrue(Math.abs(lost(looked) - 20) < 0.01, "19 right after a blow of 1, lost " + lost(looked));
            ctx.assertTrue(lost(nearer) == 0, "and nobody else, lost " + lost(nearer));
            leave(ctx, player, looked, nearer);
        });
    }

    @GameTest
    public void theFirstSkillWaitsForTheKnight(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, 1);
        PlayerProfiles profiles = PlayerProfiles.of(ctx.getLevel().getServer());
        profiles.update(player.getUUID(), p -> p.withoutUnlock("first_skill"));
        ctx.assertTrue(Skills.current().press(player, LEAP) == Skills.Outcome.UNLEARNED, "nobody has taught it yet");
        ctx.assertTrue(Skills.current().bar(player).orElseThrow().slots().get(LEAP).level() == Skills.UNTAUGHT, "the bar says so");
        ctx.assertTrue(Skills.current().view(player, 10).slots().get(LEAP).level() == Skills.UNTAUGHT, "and so does the window");
        Skills.current().teach(player, "first_skill");
        ctx.assertTrue(profiles.get(player.getUUID()).unlocks().contains("first_skill"), "the knight has taught it");
        ctx.assertTrue(Skills.current().press(player, LEAP) == Skills.Outcome.CAST, "and now the key works");
        ctx.runAfterDelay(OVER, () -> leave(ctx, player));
    }

    @GameTest(maxTicks = 100)
    public void theSwordFromTheSkyHitsAllAround(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, 5);
        Mob ahead = still(ctx, player, EntityTypes.RAVAGER, 0, 5);
        Mob behind = still(ctx, player, EntityTypes.RAVAGER, 0, -1.8);
        Mob far = still(ctx, player, EntityTypes.RAVAGER, 0, 10);
        Mob cow = still(ctx, player, EntityTypes.COW, 2, 2);
        ctx.assertTrue(Skills.current().press(player, SKY) == Skills.Outcome.CAST, "level 5 has the third");
        ctx.runAfterDelay(8, () -> ctx.assertTrue(swords(ctx, player) == 1 && lost(ahead) == 0, "it is on its way down"));
        ctx.runAfterDelay(20, () -> {
            for (Mob hit : new Mob[] {ahead, behind}) ctx.assertTrue(Math.abs(lost(hit) - 22) < 0.01, "2.2 times 10 is 22, lost " + lost(hit));
            ctx.assertTrue(lost(far) == 0 && lost(cow) == 0, "nobody too far, and no cow");
        });
        ctx.runAfterDelay(60, () -> {
            ctx.assertTrue(swords(ctx, player) == 0, "it does not stay");
            leave(ctx, player, ahead, behind, far, cow);
        });
    }

    private static int swords(GameTestHelper ctx, ServerPlayer player) {
        return ctx.getLevel().getEntitiesOfClass(Display.ItemDisplay.class, player.getBoundingBox().inflate(6)).size();
    }

    @GameTest
    public void aPressSaysWhatIsMissing(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, 1);
        Skills skills = Skills.current();
        ctx.assertTrue(skills.press(player, SWEEP) == Skills.Outcome.CLOSED, "the second opens at level 3");
        ctx.assertTrue(skills.press(player, SKY) == Skills.Outcome.CLOSED, "and the third at level 5");
        ctx.assertTrue(skills.press(player, 3) == Skills.Outcome.NO_SKILL && skills.press(player, -1) == Skills.Outcome.NO_SKILL, "there is no fourth");
        Status.current().vitals().setMana(player, 5);
        ctx.assertTrue(skills.press(player, LEAP) == Skills.Outcome.NO_MANA, "5 mana is not enough");
        ctx.assertTrue(Status.current().vitals().mana(player) == 5, "and stays");
        Status.current().vitals().setMana(player, 100);
        ItemStack weapon = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        ctx.assertTrue(skills.press(player, LEAP) == Skills.Outcome.NO_WEAPON, "it takes the class weapon");
        player.setItemInHand(InteractionHand.MAIN_HAND, weapon);
        ctx.assertTrue(skills.press(player, LEAP) == Skills.Outcome.CAST, "with everything there it works");
        leave(ctx, player);
    }

    @GameTest
    public void pointsGoIntoASlotAndMakeItStronger(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx, 3);
        Skills skills = Skills.current();
        double before = skills.view(player, 10).slots().get(LEAP).damage();
        for (int i = 0; i < 3; i++) Status.current().screen().handler().handle(player, Status.SPEND_SKILL, "0");
        Status.current().screen().handler().handle(player, Status.SPEND_SKILL, "x");
        SkillsView view = skills.view(player, 10);
        ctx.assertTrue(view.points() == 0 && view.slots().get(LEAP).points() == 2, "two points at level 3 and no more, is " + view);
        ctx.assertTrue(Math.abs(view.slots().get(LEAP).damage() - before * 1.2) < 0.001, "a tenth more for each, is " + view);
        Mob ahead = still(ctx, player, EntityTypes.RAVAGER, 0, 2);
        skills.press(player, LEAP);
        ctx.runAfterDelay(OVER, () -> {
            ctx.assertTrue(Math.abs(lost(ahead) - 22.8) < 0.01, "19 and a fifth more, lost " + lost(ahead));
            leave(ctx, player, ahead);
        });
    }
}
