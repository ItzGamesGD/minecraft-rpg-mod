package dev.itzgamesgd.rpgmod.gametest.gear;

import dev.itzgamesgd.rpgmod.combat.classes.ClassChoice;
import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gear.bound.BoundItems;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Decision 0025: real server players try every way of parting with the class weapon. */
public final class BoundItemsGameTests {
    private static ServerPlayer swordsman(GameTestHelper ctx) {
        ServerPlayer player = ctx.makeMockServerPlayerInLevel();
        player.getInventory().clearContent();
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        BlockPos at = ctx.absolutePos(new BlockPos(1, 2, 1));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        ClassChoice.Result picked = ClassSelection.current().choice().choose(ctx.getLevel().getServer(), player.getUUID(), "swordsman");
        ClassSelection.give(player, picked.kit());
        ctx.assertTrue(BoundItems.isBound(player.getMainHandItem()), "the kit's sword should be in the hand and bound");
        return player;
    }

    private static int swords(ServerPlayer player) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (ItemMarks.classWeapon(player.getInventory().getItem(slot)).isPresent()) count++;
        }
        return count;
    }

    private static boolean onTheGround(GameTestHelper ctx, java.util.function.Predicate<ItemStack> wanted) {
        AABB around = new AABB(ctx.absolutePos(new BlockPos(1, 2, 1))).inflate(12);
        return ctx.getLevel().getEntitiesOfClass(ItemEntity.class, around).stream().anyMatch(e -> wanted.test(e.getItem()));
    }

    private static void leave(GameTestHelper ctx, ServerPlayer player) {
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    @GameTest
    public void theDropKeyAndTheInventoryScreenCannotThrowItAway(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        AbstractContainerMenu menu = player.inventoryMenu;
        int hand = menu.findSlot(player.getInventory(), 0).orElseThrow();
        player.drop(false);
        player.drop(true);
        menu.clicked(hand, 0, ContainerInput.THROW, player);
        ctx.assertTrue(BoundItems.isBound(player.getMainHandItem()), "Q must leave the sword in the hand");
        menu.clicked(hand, 0, ContainerInput.PICKUP, player);
        ctx.assertTrue(BoundItems.isBound(menu.getCarried()), "it may be picked up to move it");
        menu.clicked(-999, 0, ContainerInput.PICKUP, player);
        menu.clicked(1, 0, ContainerInput.PICKUP, player);
        ctx.assertTrue(BoundItems.isBound(menu.getCarried()), "it may not leave the window or enter the crafting grid");
        menu.clicked(hand, 0, ContainerInput.PICKUP, player);
        ctx.assertTrue(swords(player) == 1 && menu.getCarried().isEmpty(), "it should be back where it was");
        ctx.assertTrue(player.drop(player.getMainHandItem().copy(), false, Prediction.SERVER_ONLY) == null, "a thrown copy goes back");
        ctx.assertTrue(!onTheGround(ctx, BoundItems::isBound), "no sword should be on the ground");
        player.getInventory().add(new ItemStack(Items.DIRT));
        int dirt = player.getInventory().findSlotMatchingItem(new ItemStack(Items.DIRT));
        menu.clicked(menu.findSlot(player.getInventory(), dirt).orElseThrow(), 0, ContainerInput.THROW, player);
        ctx.assertTrue(onTheGround(ctx, s -> s.is(Items.DIRT)), "other items are thrown as before");
        leave(ctx, player);
    }

    @GameTest
    public void itCannotBePutInAChest(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        ChestMenu chest = ChestMenu.threeRows(7, player.getInventory());
        int hand = chest.findSlot(player.getInventory(), 0).orElseThrow();
        chest.clicked(hand, 0, ContainerInput.QUICK_MOVE, player);
        chest.clicked(0, 0, ContainerInput.SWAP, player);
        chest.clicked(hand, 0, ContainerInput.PICKUP, player);
        chest.clicked(0, 0, ContainerInput.PICKUP, player);
        chest.clicked(0, 1, ContainerInput.PICKUP, player);
        chest.clicked(-999, 0, ContainerInput.QUICK_CRAFT, player);
        chest.clicked(0, 1, ContainerInput.QUICK_CRAFT, player);
        chest.clicked(-999, 2, ContainerInput.QUICK_CRAFT, player);
        ctx.assertTrue(chest.getContainer().isEmpty(), "nothing should be in the chest");
        ctx.assertTrue(BoundItems.isBound(chest.getCarried()), "the sword should still be on the cursor");
        chest.clicked(hand, 0, ContainerInput.PICKUP, player);
        // A sword that already lies in a chest, as before this rule, can be taken out.
        chest.getContainer().setItem(0, player.getInventory().removeItemNoUpdate(0));
        chest.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
        ctx.assertTrue(chest.getContainer().isEmpty() && swords(player) == 1, "taking it back must work");
        player.getInventory().setItem(3, new ItemStack(Items.BREAD, 2));
        chest.clicked(chest.findSlot(player.getInventory(), 3).orElseThrow(), 0, ContainerInput.QUICK_MOVE, player);
        ctx.assertTrue(!chest.getContainer().isEmpty(), "bread still goes into chests");
        leave(ctx, player);
    }

    @GameTest
    public void deathKeepsTheSwordAndNothingElse(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        player.getInventory().setItem(9, new ItemStack(Items.DIRT, 3));
        ItemStack offhandCopy = player.getMainHandItem().copy();
        player.getInventory().setItem(40, offhandCopy);
        // Mock players start in creative mode.
        player.setGameMode(GameType.SURVIVAL);
        // A mock player never finishes loading, which makes it invulnerable, so it dies directly.
        player.setHealth(0);
        player.die(ctx.getLevel().damageSources().genericKill());
        ctx.assertTrue(player.isDeadOrDying(), "the player should be dead");
        ctx.assertTrue(onTheGround(ctx, s -> s.is(Items.DIRT)), "other items drop as before");
        ctx.assertTrue(!onTheGround(ctx, BoundItems::isBound), "the sword should not drop, in the hand or the off hand");
        ServerPlayer back = ctx.getLevel().getServer().getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
        ctx.assertTrue(swords(back) == 2, "both marked swords should be back, got " + swords(back));
        ctx.assertTrue(BoundItems.isBound(back.getInventory().getItem(0)) && BoundItems.isBound(back.getInventory().getItem(40)),
                "in the same places");
        ctx.assertTrue(BoundItems.isBound(back.getItemBySlot(EquipmentSlot.HEAD)) && BoundItems.isBound(back.getItemBySlot(EquipmentSlot.LEGS)), "and the armor is still worn");
        ctx.assertTrue(back.getInventory().getItem(9).isEmpty(), "the dirt stays where it fell");
        leave(ctx, back);
    }

    @GameTest
    public void itCannotGoIntoBundlesStandsOrPots(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        ctx.assertTrue(!BundleContents.canItemBeInBundle(player.getMainHandItem()), "a bundle must refuse it");
        ctx.assertTrue(BundleContents.canItemBeInBundle(new ItemStack(Items.BREAD)), "a bundle still takes bread");
        var stand = ctx.spawn(EntityTypes.ARMOR_STAND, 2, 2, 1);
        ctx.assertTrue(UseEntityCallback.EVENT.invoker().interact(player, ctx.getLevel(), InteractionHand.MAIN_HAND, stand, null)
                == InteractionResult.FAIL, "an armor stand must not take it");
        ctx.setBlock(3, 2, 1, Blocks.DECORATED_POT);
        BlockPos pot = ctx.absolutePos(new BlockPos(3, 2, 1));
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pot), Direction.UP, pot, false);
        ctx.assertTrue(UseBlockCallback.EVENT.invoker().interact(player, ctx.getLevel(), InteractionHand.MAIN_HAND, hit)
                == InteractionResult.FAIL, "a pot must not take it");
        player.getInventory().setItem(0, new ItemStack(Items.BREAD));
        ctx.assertTrue(UseBlockCallback.EVENT.invoker().interact(player, ctx.getLevel(), InteractionHand.MAIN_HAND, hit)
                == InteractionResult.PASS, "a pot still takes bread");
        leave(ctx, player);
    }

    @GameTest
    public void aResetTakesTheSwordSoTheNextPickGivesOnlyOne(GameTestHelper ctx) {
        ServerPlayer player = swordsman(ctx);
        var server = ctx.getLevel().getServer();
        // Mock players all share a name, so this one is picked by a tag.
        player.addTag("rpgmod_reset_test");
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),
                "rpgmod class reset @a[tag=rpgmod_reset_test,limit=1]");
        ctx.assertTrue(swords(player) == 0, "the reset should take the sword");
        ctx.assertTrue(player.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "and the armor");
        ClassSelection.give(player, ClassSelection.current().choice().choose(server, player.getUUID(), "swordsman").kit());
        ctx.assertTrue(swords(player) == 1, "there should be exactly one sword, got " + swords(player));
        ctx.assertTrue(ItemMarks.classWeapon(player.getMainHandItem()).isPresent(), "in the hand");
        leave(ctx, player);
    }
}
