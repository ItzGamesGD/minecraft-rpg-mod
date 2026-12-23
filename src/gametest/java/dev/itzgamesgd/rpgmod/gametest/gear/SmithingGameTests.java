package dev.itzgamesgd.rpgmod.gametest.gear;

import dev.itzgamesgd.rpgmod.combat.classes.ClassChoice;
import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.Smithing;
import dev.itzgamesgd.rpgmod.gear.smithing.Smithing.Outcome;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingTrack;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/** Decision 0021: smithing on a real server with a real inventory and profile. */
public final class SmithingGameTests {
    private static final double PLAYER_ATTACK = 1.0;

    private static Smithing smithing() {
        return GearModule.smithing();
    }

    private static PlayerProfile profile(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID());
    }

    /** A player who picked the swordsman and holds the kit's sword. */
    private static ServerPlayer swordsman(GameTestHelper ctx) {
        ServerPlayer player = ctx.makeMockServerPlayerInLevel();
        player.getInventory().clearContent();
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        ClassChoice.Result picked = ClassSelection.current().choice().choose(ctx.getLevel().getServer(), player.getUUID(), "swordsman");
        ClassSelection.give(player, picked.kit());
        return player;
    }

    private static void supply(ServerPlayer player, SmithingTrack.Step step) {
        PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), p -> p.withMoney(p.money() + step.money()));
        step.materials().forEach((id, count) -> player.getInventory().add(Materials.stack(id, count)));
    }

    private static double attack(ItemStack stack) {
        return stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY)
                .compute(Attributes.ATTACK_DAMAGE, PLAYER_ATTACK, EquipmentSlot.MAINHAND);
    }

    private static void leave(GameTestHelper ctx, ServerPlayer player) {
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    @GameTest
    public void everyStepPaysExactlyAndRaisesTheSwordToTheMaximum(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        SmithingTrack track = smithing().track("swordsman").orElseThrow();
        double base = attack(player.getMainHandItem());
        for (int level = 1; level <= track.maxLevel(); level++) {
            SmithingTrack.Step step = track.next(level - 1);
            supply(player, step);
            ctx.assertTrue(!profile(player).unlocks().contains(Smithing.MAX_UNLOCK), "the maximum should not be unlocked before +" + level);
            Outcome outcome = smithing().smith(player, level);
            ctx.assertTrue(outcome == Outcome.DONE, "+" + level + " should succeed, got " + outcome);
            ctx.assertTrue(profile(player).money() == 0, "+" + level + " should cost " + step.money() + ", left " + profile(player).money());
            for (String id : step.materials().keySet()) {
                ctx.assertTrue(Materials.count(player.getInventory(), id) == 0, "+" + level + " should use up the " + id);
            }
            double now = attack(player.getMainHandItem());
            ctx.assertTrue(Math.abs(now - base - step.attack()) < 1.0E-6, "+" + level + " attack should be " + (base + step.attack()) + ", got " + now);
        }
        ctx.assertTrue(profile(player).unlocks().contains(Smithing.MAX_UNLOCK), "the last step should leave the unlock");
        ctx.assertTrue(smithing().smith(player, track.maxLevel() + 1) == Outcome.MAX_LEVEL, "there should be nothing above the maximum");
        leave(ctx, player);
    }

    @GameTest
    public void withTooLittleNothingIsTaken(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        SmithingTrack.Step step = smithing().track("swordsman").orElseThrow().next(0);
        String id = step.materials().keySet().iterator().next();
        int need = step.materials().get(id);
        player.getInventory().add(Materials.stack(id, need));
        ctx.assertTrue(smithing().smith(player, 1) == Outcome.NOT_ENOUGH, "without money it should be refused");
        ctx.assertTrue(Materials.count(player.getInventory(), id) == need, "a refused step must not take materials");
        PlayerProfiles.of(ctx.getLevel().getServer()).update(player.getUUID(), p -> p.withMoney(step.money()));
        Materials.take(player.getInventory(), id, 1);
        // The stand-in item without the mark, as mined or crafted, does not count.
        player.getInventory().add(new ItemStack(Materials.stack(id, 1).getItem(), 64));
        ctx.assertTrue(smithing().smith(player, 1) == Outcome.NOT_ENOUGH, "one material short should be refused");
        ctx.assertTrue(profile(player).money() == step.money(), "a refused step must not take money");
        ctx.assertTrue(smithing().state(player).equals(WeaponState.NEW), "a refused step must not raise the weapon");
        leave(ctx, player);
    }

    @GameTest
    public void aSecondClickDoesNotPayTwice(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        SmithingTrack track = smithing().track("swordsman").orElseThrow();
        supply(player, track.next(0));
        supply(player, track.next(1));
        ctx.assertTrue(smithing().smith(player, 1) == Outcome.DONE, "the first click should count");
        ctx.assertTrue(smithing().smith(player, 1) == Outcome.OUT_OF_DATE, "the second click should not");
        ctx.assertTrue(smithing().state(player).level() == 1 && profile(player).money() == track.next(1).money(),
                "only one step should be paid, money left " + profile(player).money());
        leave(ctx, player);
    }

    @GameTest
    public void aCrackedSwordIsWeakerAndTheFirstSmithingMendsIt(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        SmithingTrack track = smithing().track("swordsman").orElseThrow();
        double base = attack(player.getMainHandItem());
        smithing().set(player, new WeaponState(0, true));
        ctx.assertTrue(attack(player.getMainHandItem()) == base + track.crackedAttack(), "a cracked sword should be weaker");
        ctx.assertTrue(attack(player.getMainHandItem()) > PLAYER_ATTACK, "a cracked sword should still beat a bare hand");
        supply(player, track.next(0));
        ctx.assertTrue(smithing().smith(player, 1) == Outcome.DONE, "mending should succeed");
        ctx.assertTrue(smithing().state(player).equals(new WeaponState(1, false)), "the crack should be gone");
        ctx.assertTrue(attack(player.getMainHandItem()) == base + track.next(0).attack(), "the sword should be +1");
        leave(ctx, player);
    }

    @GameTest
    public void theSwordShowsItsHoldersLevelAndLosingItLosesNothing(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        double base = attack(player.getMainHandItem());
        ItemStack old = player.getMainHandItem().copy();
        smithing().set(player, new WeaponState(4, false));
        player.getInventory().clearContent();
        ctx.assertTrue(smithing().smith(player, 5) == Outcome.NO_WEAPON, "smithing needs the weapon at hand");
        player.getInventory().add(old);
        smithing().showOnItems(player);
        ItemStack found = player.getMainHandItem();
        ctx.assertTrue(attack(found) > base, "an old copy should show the profile's level");
        ItemStack before = found.copy();
        smithing().showOnItems(player);
        ctx.assertTrue(ItemStack.matches(before, found), "showing it again should change nothing");
        // In the hands of someone without the class it is a plain sword again.
        PlayerProfiles.of(ctx.getLevel().getServer()).update(player.getUUID(), PlayerProfile::withoutClass);
        smithing().showOnItems(player);
        ctx.assertTrue(attack(found) == base, "another player's sword should not bring its level along");
        ctx.assertTrue(smithing().smith(player, 5) == Outcome.NO_CLASS, "without a class there is nothing to smith");
        leave(ctx, player);
    }
}
