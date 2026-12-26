package dev.itzgamesgd.rpgmod.gametest.gear;

import dev.itzgamesgd.rpgmod.combat.classes.ClassChoice;
import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.item.Supplies;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.exchange.Exchange;
import dev.itzgamesgd.rpgmod.gear.shop.Shops;
import dev.itzgamesgd.rpgmod.gear.smithing.Smithing.Outcome;
import dev.itzgamesgd.rpgmod.gear.smithing.Smithing;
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

/** Decisions 0021 and 0051: smithing, breaking through and changing currencies on a real server with a real inventory and profile. */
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

    private static void supply(ServerPlayer player, SmithingTrack.Cost cost) {
        cost.money().forEach((id, count) -> PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), p -> p.addMoney(id, count)));
        cost.materials().forEach((id, count) -> Materials.add(player, id, count));
    }

    private static double attack(ItemStack stack) {
        return stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY)
                .compute(Attributes.ATTACK_DAMAGE, PLAYER_ATTACK, EquipmentSlot.MAINHAND);
    }

    private static void leave(GameTestHelper ctx, ServerPlayer player) {
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    private static void paid(GameTestHelper ctx, ServerPlayer player, SmithingTrack.Cost cost, String what) {
        cost.money().keySet().forEach(id -> ctx.assertTrue(profile(player).money(id) == 0, what + " should use up the " + id));
        cost.materials().keySet().forEach(id -> ctx.assertTrue(Materials.count(player, id) == 0, what + " should use up the " + id));
    }

    @GameTest
    public void everyStepPaysExactlyAndRaisesTheSwordToTheMaximum(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        SmithingTrack.Tier track = smithing().track("swordsman").orElseThrow().tiers().getFirst();
        double base = attack(player.getMainHandItem());
        for (int level = 1; level <= track.maxLevel(); level++) {
            SmithingTrack.Step step = track.next(level - 1);
            supply(player, step.cost());
            ctx.assertTrue(!profile(player).unlocks().contains(Smithing.MAX_UNLOCK), "the maximum should not be unlocked before +" + level);
            Outcome outcome = smithing().smith(player, level);
            ctx.assertTrue(outcome == Outcome.DONE, "+" + level + " should succeed, got " + outcome);
            paid(ctx, player, step.cost(), "+" + level);
            double now = attack(player.getMainHandItem());
            ctx.assertTrue(Math.abs(now - base - step.attack()) < 1.0E-6, "+" + level + " attack should be " + (base + step.attack()) + ", got " + now);
        }
        ctx.assertTrue(profile(player).unlocks().contains(Smithing.MAX_UNLOCK), "the last step should leave the unlock");
        ctx.assertTrue(smithing().smith(player, track.maxLevel() + 1) == Outcome.MAX_LEVEL, "there should be no step above the maximum");
        leave(ctx, player);
    }

    @GameTest
    public void aBreakthroughStartsTheNextTierNoWeaker(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        SmithingTrack track = smithing().track("swordsman").orElseThrow();
        SmithingTrack.Tier first = track.tiers().getFirst();
        SmithingTrack.Breakthrough way = first.breakthrough().orElseThrow();
        double base = attack(player.getMainHandItem());
        smithing().set(player, new WeaponState(first.maxLevel() - 1, false));
        supply(player, way.cost());
        ctx.assertTrue(smithing().breakThrough(player, 1) == Outcome.OUT_OF_DATE, "not before the last step");
        smithing().set(player, new WeaponState(first.maxLevel(), false));
        double before = attack(player.getMainHandItem());
        ctx.assertTrue(smithing().breakThrough(player, 1) == Outcome.LOCKED, "not before there is something that cuts the stone");
        QuestSkips.to(player, "spreading_stones", 0);
        // The quests on the way paid as well. Here it is about what the smith takes.
        way.cost().money().forEach((id, count) -> PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), p -> p.withMoney(id, count)));
        way.cost().materials().forEach((id, count) -> Materials.take(player, id, Materials.count(player, id) - count));
        ctx.assertTrue(smithing().breakThrough(player, 1) == Outcome.DONE, "then it is open");
        paid(ctx, player, way.cost(), "the breakthrough");
        ctx.assertTrue(smithing().state(player).equals(new WeaponState(1, 0, false)), "it is the next tier at +0, is " + smithing().state(player));
        ctx.assertTrue(attack(player.getMainHandItem()) >= before, "and no weaker, " + before + " before and " + attack(player.getMainHandItem()) + " after");
        ctx.assertTrue(smithing().breakThrough(player, 1) == Outcome.OUT_OF_DATE, "a second click does nothing");
        SmithingTrack.Tier second = track.tiers().get(1);
        for (int level = 1; level <= second.maxLevel(); level++) {
            supply(player, second.next(level - 1).cost());
            ctx.assertTrue(smithing().smith(player, level) == Outcome.DONE, "the next tier's +" + level);
            paid(ctx, player, second.next(level - 1).cost(), "+" + level);
        }
        ctx.assertTrue(attack(player.getMainHandItem()) == base + second.next(second.maxLevel() - 1).attack(), "it ends as strong as the file says");
        ctx.assertTrue(smithing().smith(player, second.maxLevel() + 1) == Outcome.MAX_LEVEL && smithing().breakThrough(player, 2) == Outcome.MAX_LEVEL, "nothing comes after the last tier");
        leave(ctx, player);
    }

    @GameTest
    public void currenciesChangeBothWaysAtTheSameRate(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        Exchange exchange = GearModule.exchange();
        PlayerProfiles.of(ctx.getLevel().getServer()).update(player.getUUID(), p -> p.withMoney("gold", 250));
        ctx.assertTrue(!exchange.change(player, "sapphire", 3, true) && profile(player).money("gold") == 250, "250 gold are not three sapphires");
        ctx.assertTrue(exchange.change(player, "sapphire", 2, true), "but two");
        ctx.assertTrue(profile(player).money("gold") == 50 && profile(player).money("sapphire") == 2, "for 200 gold, has " + profile(player));
        ctx.assertTrue(!exchange.change(player, "crystal", 1, false) && !exchange.change(player, "gold", 1, true) && !exchange.change(player, "sapphire", 0, false), "no crystal to change, and nothing below gold");
        ctx.assertTrue(exchange.change(player, "sapphire", 1, false) && profile(player).money("gold") == 150 && profile(player).money("sapphire") == 1, "and back without a loss");
        leave(ctx, player);
    }

    @GameTest
    public void potionsAreBoughtForGold(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        Shops shops = GearModule.shops();
        int before = Supplies.good(player, "health_potion").count();
        int stacks = player.getInventory().getNonEquipmentItems().stream().mapToInt(stack -> stack.isEmpty() ? 0 : 1).sum();
        PlayerProfiles.of(ctx.getLevel().getServer()).update(player.getUUID(), p -> p.withMoney("gold", 110));
        ctx.assertTrue(!shops.buy(player, "potion_seller", "health_potion", 10) && profile(player).money("gold") == 110, "110 gold are not ten potions");
        ctx.assertTrue(shops.buy(player, "potion_seller", "health_potion", 5) && profile(player).money("gold") == 10, "but five, has " + profile(player).money("gold"));
        ctx.assertTrue(Supplies.good(player, "health_potion").count() == before + 5, "they are in the bag, " + before + " before and " + Supplies.good(player, "health_potion").count() + " after");
        ctx.assertTrue(before > 0 && player.getInventory().getNonEquipmentItems().stream().mapToInt(stack -> stack.isEmpty() ? 0 : 1).sum() == stacks, "with those from the start in one slot");
        ctx.assertTrue(!shops.buy(player, "potion_seller", "health_potion", 1) && !shops.buy(player, "potion_seller", "health_potion", 0) && !shops.buy(player, "potion_seller", "health_potion", -5)
                && !shops.buy(player, "potion_seller", "stone", 1) && !shops.buy(player, "nobody", "health_potion", 1), "nothing else is sold");
        ctx.assertTrue(profile(player).money("gold") == 10, "and nothing taken for it");
        leave(ctx, player);
    }

    @GameTest
    public void withTooLittleNothingIsTaken(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        SmithingTrack.Cost step = smithing().track("swordsman").orElseThrow().tiers().getFirst().next(0).cost();
        String id = step.materials().keySet().iterator().next();
        int need = step.materials().get(id);
        Materials.add(player, id, need);
        ctx.assertTrue(smithing().smith(player, 1) == Outcome.NOT_ENOUGH, "without money it should be refused");
        ctx.assertTrue(Materials.count(player, id) == need, "a refused step must not take materials");
        PlayerProfiles.of(ctx.getLevel().getServer()).update(player.getUUID(), p -> p.withMoney("gold", step.money().get("gold")));
        Materials.take(player, id, 1);
        // The stand-in item without the mark, as mined or crafted, does not count.
        player.getInventory().add(new ItemStack(Materials.stack(id, 1).getItem(), 64));
        ctx.assertTrue(smithing().smith(player, 1) == Outcome.NOT_ENOUGH, "one material short should be refused");
        ctx.assertTrue(profile(player).money("gold") == step.money().get("gold"), "a refused step must not take money");
        ctx.assertTrue(smithing().state(player).equals(WeaponState.NEW), "a refused step must not raise the weapon");
        leave(ctx, player);
    }

    @GameTest
    public void aSecondClickDoesNotPayTwice(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        SmithingTrack.Tier track = smithing().track("swordsman").orElseThrow().tiers().getFirst();
        supply(player, track.next(0).cost());
        supply(player, track.next(1).cost());
        ctx.assertTrue(smithing().smith(player, 1) == Outcome.DONE, "the first click should count");
        ctx.assertTrue(smithing().smith(player, 1) == Outcome.OUT_OF_DATE, "the second click should not");
        ctx.assertTrue(smithing().state(player).level() == 1 && profile(player).money("gold") == track.next(1).cost().money().get("gold"),
                "only one step should be paid, money left " + profile(player).money("gold"));
        leave(ctx, player);
    }

    @GameTest
    public void aCrackIsOnlySeenAndTheFirstSmithingMendsIt(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        SmithingTrack track = smithing().track("swordsman").orElseThrow();
        double base = attack(player.getMainHandItem());
        smithing().set(player, new WeaponState(0, true));
        ctx.assertTrue(attack(player.getMainHandItem()) == base, "a crack should cost no attack");
        ctx.assertTrue(track.cracked().equals(player.getMainHandItem().get(DataComponents.ITEM_MODEL)), "the crack should be seen");
        supply(player, track.tiers().getFirst().next(0).cost());
        ctx.assertTrue(smithing().smith(player, 1) == Outcome.DONE, "mending should succeed");
        ctx.assertTrue(smithing().state(player).equals(new WeaponState(1, false)) && track.model().equals(player.getMainHandItem().get(DataComponents.ITEM_MODEL)),
                "the crack should be gone");
        ctx.assertTrue(attack(player.getMainHandItem()) == base + track.tiers().getFirst().next(0).attack(), "the sword should be +1");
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

    /** Decision 0066: numbers in the profile, with no room to run out of; items of before go there too. */
    @GameTest
    public void materialsLieInThePouchAndTakeNoSlots(GameTestHelper ctx) {
        ServerPlayer player = ctx.makeMockServerPlayerInLevel();
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        Materials.add(player, "steel", 5000);
        ctx.assertTrue(player.getInventory().isEmpty() && Materials.count(player, "steel") == 5000, "5000 pieces and an empty inventory");
        player.getInventory().setItem(3, Materials.stack("steel", 40));
        player.getInventory().setItem(9, Materials.stack("iron_scrap", 7));
        ItemStack ingots = new ItemStack(Materials.stack("steel", 1).getItem(), 9);
        player.getInventory().setItem(4, ingots);
        Materials.collect(player);
        ctx.assertTrue(Materials.count(player, "steel") == 5040 && Materials.count(player, "iron_scrap") == 7, "what lay in the slots is counted");
        ctx.assertTrue(player.getInventory().getItem(3).isEmpty() && player.getInventory().getItem(9).isEmpty(), "and lies there no more");
        ctx.assertTrue(player.getInventory().getItem(4).getCount() == 9, "an item without the mark is left alone");
        Materials.take(player, "steel", 5040);
        ctx.assertTrue(Materials.count(player, "steel") == 0, "taken to the last one");
        Materials.add(player, "steel", Integer.MAX_VALUE);
        Materials.add(player, "steel", 1);
        ctx.assertTrue(Materials.count(player, "steel") == Integer.MAX_VALUE, "it stops at the largest number instead of running over");
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }
}
