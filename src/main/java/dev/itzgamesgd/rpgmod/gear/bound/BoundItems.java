package dev.itzgamesgd.rpgmod.gear.bound;

import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Which items are bound to their player and the rules that keep them there: the class weapon, the class armor (decision 0096)
 * and what the story lets them carry (decision 0079). They may move
 * freely within the player's own inventory; everything that would put it anywhere else is refused. The rules in the
 * {@code gear.mixin} package cover what the game gives no event for.
 */
public final class BoundItems {
    private BoundItems() {
    }

    public static boolean isBound(ItemStack stack) {
        return !stack.isEmpty() && (ItemMarks.classWeapon(stack).isPresent() || ItemMarks.classArmor(stack).isPresent() || ItemMarks.keepsake(stack).isPresent());
    }

    /** Hooks the Fabric events. Called once by the gear module. */
    public static void install() {
        // Death drops skip bound items (see InventoryMixin); this hands them on to the respawned player.
        ServerPlayerEvents.COPY_FROM.register((from, to, alive) -> {
            if (!alive) giveBack(from.getInventory(), to.getInventory());
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            boolean holder = entity instanceof ItemFrame || entity instanceof ArmorStand || entity instanceof Allay;
            return holder && isBound(player.getItemInHand(hand)) ? refuse(player) : InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            BlockState state = level.getBlockState(hit.getBlockPos());
            return wouldTake(state, player, hand) ? refuse(player) : InteractionResult.PASS;
        });
    }

    /** Shelves and decorated pots swallow the held item; a powered shelf swaps the whole hotbar. */
    private static boolean wouldTake(BlockState state, Player player, InteractionHand hand) {
        if (state.getBlock() instanceof DecoratedPotBlock) return isBound(player.getItemInHand(hand));
        if (!(state.getBlock() instanceof ShelfBlock)) return false;
        if (isBound(player.getItemInHand(hand))) return true;
        if (!state.getOptionalValue(BlockStateProperties.POWERED).orElse(false)) return false;
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            if (isBound(player.getInventory().getItem(slot))) return true;
        }
        return false;
    }

    private static InteractionResult refuse(Player player) {
        tell(player);
        return InteractionResult.FAIL;
    }

    /** Says why nothing happened. Does nothing on the client. */
    public static void tell(Player player) {
        if (player instanceof ServerPlayer server) server.sendOverlayMessage(Component.translatable("message.rpgmod.bound"));
    }

    /** Whether this click in this menu would take a bound item out of the player's inventory. */
    public static boolean blocksClick(AbstractContainerMenu menu, int slotId, int button, ContainerInput input, Player player) {
        Inventory inventory = player.getInventory();
        Slot slot = slotId >= 0 && slotId < menu.slots.size() ? menu.slots.get(slotId) : null;
        boolean own = slot != null && slot.container == inventory;
        return switch (input) {
            // -999 is a click outside the window, which throws the item away.
            case PICKUP -> isBound(menu.getCarried()) && slotId != -1 && !own;
            case QUICK_CRAFT -> slot != null && !own && isBound(menu.getCarried());
            // In the player's own inventory screen a shift click only moves between hotbar, pack and armor.
            case QUICK_MOVE -> own && menu != player.inventoryMenu && isBound(slot.getItem());
            case SWAP -> slot != null && !own && button >= 0 && button < inventory.getContainerSize()
                    && isBound(inventory.getItem(button));
            case THROW -> slot != null && isBound(slot.getItem());
            default -> false;
        };
    }

    private static void giveBack(Inventory from, Inventory to) {
        for (int slot = 0; slot < from.getContainerSize(); slot++) {
            ItemStack stack = from.getItem(slot);
            // With keepInventory the new player already has it.
            if (!isBound(stack) || isBound(to.getItem(slot))) continue;
            if (to.getItem(slot).isEmpty()) to.setItem(slot, stack.copy());
            else to.add(stack.copy());
        }
    }
}
