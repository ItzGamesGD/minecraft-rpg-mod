package dev.itzgamesgd.rpgmod.gametest.combat;

import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.combat.status.Status;
import dev.itzgamesgd.rpgmod.combat.status.StatusLine;
import dev.itzgamesgd.rpgmod.combat.status.StatusView;
import dev.itzgamesgd.rpgmod.combat.status.Vitals;
import dev.itzgamesgd.rpgmod.core.item.Good;
import dev.itzgamesgd.rpgmod.core.item.Materials;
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
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Decision 0046: no hunger, health back after a fight, mana back always, and what the player is shown. */
public final class StatusGameTests {
    private static final int WAIT = 60;

    /** A swordsman with the kit, so high up that the mobs of other tests do not come after them. */
    private static ServerPlayer swordsman(GameTestHelper ctx) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        MinecraftServer server = ctx.getLevel().getServer();
        player.getInventory().clearContent();
        PlayerProfiles.of(server).reset(player.getUUID());
        ClassSelection.give(player, ClassSelection.current().choice().choose(server, player.getUUID(), "swordsman").kit());
        // The knight of the yard teaches the first skill in the story (decision 0111).
        PlayerProfiles.of(server).update(player.getUUID(), p -> p.withUnlock("first_skill"));
        BlockPos at = ctx.absolutePos(new BlockPos(3, 80, 3));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return player;
    }

    private static void leave(GameTestHelper ctx, ServerPlayer player) {
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    @GameTest
    public void nobodyGetsHungryOrHealsByFood(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        player.setHealth(10);
        player.getFoodData().setFoodLevel(3);
        player.getFoodData().addExhaustion(40);
        for (int i = 0; i < 200; i++) player.getFoodData().tick(player);
        ctx.assertTrue(player.getFoodData().getFoodLevel() == 20, "always full, was " + player.getFoodData().getFoodLevel());
        ctx.assertTrue(player.getHealth() == 10, "food should not heal, health is " + player.getHealth());
        leave(ctx, player);
    }

    @GameTest(maxTicks = 40 + WAIT)
    public void healthAndManaComeBackAfterAFight(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        Vitals vitals = Status.current().vitals();
        ctx.assertTrue(vitals.mana(player) == 100, "all of the mana to begin with, was " + vitals.mana(player));
        player.setHealth(10);
        vitals.setMana(player, 0);
        ctx.runAfterDelay(WAIT, () -> {
            // 1 and 4 a second, given out every half second.
            ctx.assertTrue(Math.abs(player.getHealth() - 13) <= 0.5, "health should be about 13, is " + player.getHealth());
            ctx.assertTrue(Math.abs(vitals.mana(player) - 12) <= 2, "mana should be about 12, is " + vitals.mana(player));
            leave(ctx, player);
        });
    }

    @GameTest(maxTicks = 40 + WAIT)
    public void nobodyHealsInAFightButManaComesBack(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        Vitals vitals = Status.current().vitals();
        player.setHealth(10);
        vitals.setMana(player, 0);
        Zombie zombie = EntityTypes.ZOMBIE.create(ctx.getLevel(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        zombie.setNoGravity(true);
        zombie.snapTo(player.getX() + 15, player.getY(), player.getZ(), 0, 0);
        ctx.getLevel().addFreshEntity(zombie);
        ctx.onEachTick(() -> zombie.setTarget(player));
        ctx.runAfterDelay(WAIT, () -> {
            boolean fighting = vitals.fighting(player);
            float health = player.getHealth();
            int mana = vitals.mana(player);
            zombie.discard();
            ctx.assertTrue(fighting, "someone is after the player");
            ctx.assertTrue(health <= 10, "no healing in a fight, health is " + health);
            ctx.assertTrue(mana >= 10, "mana comes back in a fight too, is " + mana);
            leave(ctx, player);
        });
    }

    @GameTest
    public void aBlowIsAFight(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        ctx.assertTrue(!Status.current().vitals().fighting(player), "nothing has happened yet");
        player.hurtServer(ctx.getLevel(), ctx.getLevel().damageSources().generic(), 1);
        ctx.assertTrue(Status.current().vitals().fighting(player), "a blow should count as a fight");
        leave(ctx, player);
    }

    @GameTest
    public void theKitHasPotionsThatHeal(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        ItemStack potions = ItemStack.EMPTY;
        for (ItemStack stack : player.getInventory()) if (stack.is(Items.POTION)) potions = stack;
        ctx.assertTrue(potions.getCount() == 5, "five potions in the kit, got " + potions);
        ctx.assertTrue(potions.getUseDuration(player) == 16, "drunk in 0.8 s, takes " + potions.getUseDuration(player));
        player.setHealth(5);
        ItemStack left = potions.finishUsingItem(ctx.getLevel(), player);
        ctx.assertTrue(player.getHealth() == 13, "a potion should heal 8, health is " + player.getHealth());
        ctx.assertTrue(left.getCount() == 4 && player.getInventory().countItem(Items.GLASS_BOTTLE) == 0, "one used and no empty bottle, got " + left);
        leave(ctx, player);
    }

    @GameTest
    public void thePlayerIsShownAsTheyAre(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        PlayerProfiles.of(ctx.getLevel().getServer()).update(player.getUUID(), p -> p.withMoney("gold", 350));
        GearModule.smithing().set(player, new WeaponState(4, false));
        Materials.add(player, "iron_scrap", 7);
        StatusLine line = Status.current().line(player).orElseThrow();
        ctx.assertTrue(line.money().size() == 1 && line.money().getFirst().count() == 350 && line.weaponLevel() == 4 && line.maxMana() == 100 && line.weapon().isPresent(), "the line is " + line);
        StatusView view = Status.current().view(player).orElseThrow();
        ctx.assertTrue(view.weapon().orElseThrow().level() == 4 && view.weapon().get().maxLevel() == 10, "the weapon is " + view.weapon());
        ctx.assertTrue(view.goods().stream().map(Good::count).toList().equals(List.of(350, 7, 0)), "gold, scrap and steel, not " + view.goods());
        Materials.add(player, "violet_crystal", 1);
        List<Good> found = Status.current().view(player).orElseThrow().goods();
        ctx.assertTrue(found.stream().map(Good::count).toList().equals(List.of(350, 7, 0, 1)), "a rare one is listed once there is one, not " + found);
        Materials.take(player, "violet_crystal", 1);
        ctx.assertTrue(!view.moves(), "no moves learned yet");
        ctx.assertTrue(view.equals(Status.current().view(player).orElseThrow()), "nothing changed, so the window is not sent again");
        player.getInventory().clearContent();
        ctx.assertTrue(Status.current().line(player).orElseThrow().weapon().isEmpty(), "without the weapon there is none to show");
        leave(ctx, player);
    }
}
