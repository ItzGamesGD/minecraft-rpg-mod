package dev.itzgamesgd.rpgmod.gametest.gear;

import dev.itzgamesgd.rpgmod.combat.classes.ClassChoice;
import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.bound.BoundItems;
import dev.itzgamesgd.rpgmod.gear.smithing.ArmorState;
import dev.itzgamesgd.rpgmod.gear.smithing.Gives;
import dev.itzgamesgd.rpgmod.gear.smithing.Ladder;
import dev.itzgamesgd.rpgmod.gear.smithing.Piece;
import dev.itzgamesgd.rpgmod.gear.smithing.Smithable;
import dev.itzgamesgd.rpgmod.gear.smithing.Smithing.Outcome;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingTrack;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import java.util.List;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/** Decision 0096: the three pieces of the class armor on a real server with a real inventory and profile. */
public final class ArmorGameTests {
    private static final List<Piece> PIECES = List.of(Piece.HELMET, Piece.CHEST, Piece.LEGS);

    private static PlayerProfile profile(ServerPlayer player) {
        return PlayerProfiles.of(player.level().getServer()).get(player.getUUID());
    }

    private static ServerPlayer swordsman(GameTestHelper ctx) {
        ServerPlayer player = ctx.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        ClassChoice.Result picked = ClassSelection.current().choice().choose(ctx.getLevel().getServer(), player.getUUID(), "swordsman");
        ClassSelection.give(player, picked.kit());
        return player;
    }

    private static void breakWeaponThrough(ServerPlayer player) {
        GearModule.smithing().set(player, new WeaponState(1, 0, false));
    }

    private static Smithable work(Piece piece) {
        return GearModule.armor().piece(piece);
    }

    private static void supply(ServerPlayer player, SmithingTrack.Cost cost) {
        cost.money().forEach((id, count) -> PlayerProfiles.of(player.level().getServer()).update(player.getUUID(), p -> p.addMoney(id, count)));
        cost.materials().forEach((id, count) -> Materials.add(player, id, count));
    }

    private static void paid(GameTestHelper ctx, ServerPlayer player, SmithingTrack.Cost cost, String what) {
        cost.money().keySet().forEach(id -> ctx.assertTrue(profile(player).money(id) == 0, what + " should use up the " + id));
        cost.materials().keySet().forEach(id -> ctx.assertTrue(Materials.count(player, id) == 0, what + " should use up the " + id));
    }

    private static void leave(GameTestHelper ctx, ServerPlayer player) {
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    @GameTest
    public void theKitIsWornAndCannotBeLost(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        for (Piece piece : PIECES) {
            ItemStack worn = player.getItemBySlot(piece.slot());
            ctx.assertTrue(ItemMarks.classArmor(worn).filter("swordsman"::equals).isPresent(), piece + " should be worn, is " + worn);
            ctx.assertTrue(BoundItems.isBound(worn), piece + " belongs to its player");
            ctx.assertTrue(work(piece).item(player).filter(worn::equals).isPresent(), "and the smith finds " + piece);
        }
        leave(ctx, player);
    }

    @GameTest
    public void theSmithTakesArmorOnlyAfterTheWeaponBrokeThrough(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        GearModule.smithing().set(player, new WeaponState(0, 10, false));
        for (Piece piece : PIECES) {
            supply(player, work(piece).ladder(player).orElseThrow().tiers().getFirst().next(0).cost());
            ctx.assertTrue(work(piece).smith(player, 1) == Outcome.LOCKED && work(piece).closed(player).isPresent(), piece + " should wait for the weapon");
        }
        breakWeaponThrough(player);
        ctx.assertTrue(work(Piece.HELMET).smith(player, 1) == Outcome.DONE, "then it is open");
        leave(ctx, player);
    }

    @GameTest
    public void eachPieceClimbsByItselfAndPaysExactly(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        breakWeaponThrough(player);
        for (Piece piece : PIECES) {
            Smithable work = work(piece);
            Ladder ladder = work.ladder(player).orElseThrow();
            for (int tier = 0; tier < ladder.tiers().size(); tier++) {
                SmithingTrack.Tier at = ladder.tiers().get(tier);
                for (int level = 1; level <= at.maxLevel(); level++) {
                    ctx.assertTrue(work.smith(player, level) == Outcome.NOT_ENOUGH, piece + " +" + level + " is not free");
                    supply(player, at.next(level - 1).cost());
                    ctx.assertTrue(work.smith(player, level) == Outcome.DONE, piece + " +" + level + " never fails");
                    paid(ctx, player, at.next(level - 1).cost(), piece + " +" + level);
                    ctx.assertTrue(work.smith(player, level) != Outcome.DONE, "a second click does nothing");
                }
                ctx.assertTrue(work.smith(player, at.maxLevel() + 1) == Outcome.MAX_LEVEL, "nothing above the last step");
                if (at.breakthrough().isEmpty()) continue;
                supply(player, at.breakthrough().get().cost());
                ctx.assertTrue(work.breakThrough(player, tier + 1) == Outcome.DONE, piece + " breaks through");
                paid(ctx, player, at.breakthrough().get().cost(), "the breakthrough of " + piece);
            }
            ctx.assertTrue(work.breakThrough(player, ladder.tiers().size()) == Outcome.MAX_LEVEL, "nothing after the last tier");
            for (Piece other : PIECES) {
                if (other.compareTo(piece) > 0) ctx.assertTrue(work(other).state(player).equals(WeaponState.NEW), other + " is still new after " + piece);
            }
        }
        ctx.assertTrue(GearModule.smithing().state(player).equals(new WeaponState(1, 0, false)), "the weapon is left alone");
        ctx.assertTrue(GearModule.armor().worn(player, Gives.HEALTH) == 20 && Math.abs(GearModule.armor().worn(player, Gives.PROTECTION) - 15) < 1.0E-6,
                "all of grade D at +10 is 20% health and 15% less damage");
        leave(ctx, player);
    }

    @GameTest
    public void theHelmetGivesHealthOnlyWhileItIsWorn(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        float before = player.getMaxHealth();
        player.setHealth(before);
        work(Piece.HELMET).set(player, new WeaponState(0, 10, false));
        ctx.assertTrue(Math.abs(player.getMaxHealth() - before * 1.1F) < 0.001 && player.getHealth() == player.getMaxHealth(), "10% more, and there at once, is " + player.getMaxHealth());
        ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        player.getInventory().add(helmet.copy());
        GearModule.armor().showOnItems(player);
        ctx.assertTrue(player.getMaxHealth() == before && player.getHealth() == before, "not in the bag");
        player.setHealth(before / 2);
        player.setItemSlot(EquipmentSlot.HEAD, helmet.copy());
        GearModule.armor().showOnItems(player);
        ctx.assertTrue(player.getMaxHealth() > before && player.getHealth() == before / 2, "putting it on heals nothing, has " + player.getHealth());
        leave(ctx, player);
    }

    @GameTest(maxTicks = 120)
    public void chestAndLegsLessenABlowButNotAFall(GameTestHelper ctx) {
        // The game's own mock player cannot be hurt.
        ServerPlayer player = SurvivalPlayer.join(ctx);
        ClassSelection.give(player, ClassSelection.current().choice().choose(ctx.getLevel().getServer(), player.getUUID(), "swordsman").kit());
        // The points of armor the chest has by itself would only blur the count.
        player.getAttribute(Attributes.ARMOR).setBaseValue(-30);
        player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        Zombie zombie = ctx.spawn(EntityTypes.ZOMBIE, 1, 1, 1);
        zombie.setNoAi(true);
        DamageSource blow = player.damageSources().mobAttack(zombie), fall = player.damageSources().fall();
        // Nobody is hurt twice within half a second.
        close(ctx, lost(player, blow), 10, "at first a blow of 10");
        work(Piece.CHEST).set(player, new WeaponState(1, 10, false));
        work(Piece.LEGS).set(player, new WeaponState(1, 10, false));
        ctx.runAfterDelay(25, () -> close(ctx, lost(player, blow), 8.5, "with 15% less"));
        ctx.runAfterDelay(50, () -> close(ctx, lost(player, fall), 10, "a fall"));
        ctx.runAfterDelay(75, () -> {
            player.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
            close(ctx, lost(player, blow), 9.1, "without the leggings, 9% less");
            zombie.discard();
            leave(ctx, player);
        });
    }

    private static void close(GameTestHelper ctx, float lost, double wanted, String what) {
        ctx.assertTrue(Math.abs(lost - wanted) < 0.001, what + " should cost " + wanted + ", costs " + lost);
    }

    private static float lost(ServerPlayer player, DamageSource source) {
        player.setHealth(100);
        player.hurtServer(player.level(), source, 10);
        return 100 - player.getHealth();
    }

    @GameTest
    public void whoComesBackFromAnOldWorldHasTheWholeArmor(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        // Before decision 0096: a plain chestplate in the bag, a lost helmet, and never any leggings.
        for (Piece piece : PIECES) player.setItemSlot(piece.slot(), ItemStack.EMPTY);
        player.getInventory().setItem(20, new ItemStack(Items.LEATHER_CHESTPLATE));
        ServerPlayerEvents.JOIN.invoker().onJoin(player);
        ctx.assertTrue(ItemMarks.classArmor(player.getInventory().getItem(20)).isPresent(), "the old chestplate is now the class's own, where it was");
        ctx.assertTrue(work(Piece.HELMET).item(player).isPresent() && work(Piece.LEGS).item(player).isPresent(), "and the others are given");
        int before = count(player);
        ServerPlayerEvents.JOIN.invoker().onJoin(player);
        ctx.assertTrue(before == 3 && count(player) == 3, "once, has " + count(player));
        leave(ctx, player);
    }

    private static int count(ServerPlayer player) {
        int found = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (ItemMarks.classArmor(player.getInventory().getItem(slot)).isPresent()) found++;
        }
        return found;
    }

    @GameTest
    public void theProfileKeepsIt(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        work(Piece.LEGS).set(player, new WeaponState(1, 4, false));
        ArmorState state = profile(player).section(ArmorState.SECTION);
        ctx.assertTrue(state.of(Piece.LEGS).equals(new WeaponState(1, 4, false)) && state.of(Piece.CHEST).equals(WeaponState.NEW), "each by itself, is " + state);
        String name = player.getItemBySlot(EquipmentSlot.LEGS).getHoverName().getString();
        ctx.assertTrue(name.contains("+4"), "and the item shows it, is " + name);
        leave(ctx, player);
    }
}
