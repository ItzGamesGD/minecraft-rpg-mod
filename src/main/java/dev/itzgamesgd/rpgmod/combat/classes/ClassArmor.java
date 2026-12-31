package dev.itzgamesgd.rpgmod.combat.classes;

import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Makes sure that a player has every piece of their class's armor (decision 0096). Kits from before it had no leggings, and
 * their armor was like any other: it could be lost, and nothing told it apart.
 */
final class ClassArmor {
    private ClassArmor() {
    }

    /** Turns what they have of an old kit into the piece it is, where it lies, and gives what is missing. */
    static void restore(ServerPlayer player, ClassChoice choice) {
        choice.classOf(player.level().getServer(), player.getUUID()).flatMap(choice.roster()::get)
                .ifPresent(definition -> restore(player, ClassChoice.kit(definition, player.registryAccess())));
    }

    private static void restore(ServerPlayer player, List<ItemStack> kit) {
        Inventory inventory = player.getInventory();
        for (ItemStack piece : kit) {
            if (ItemMarks.classArmor(piece).isEmpty() || has(player, piece)) continue;
            EquipmentSlot slot = player.getEquipmentSlotForItem(piece);
            if (old(player.getItemBySlot(slot), piece)) {
                player.setItemSlot(slot, piece.copy());
                continue;
            }
            int lies = find(inventory, piece);
            if (lies >= 0) inventory.setItem(lies, piece.copy());
            else if (player.getItemBySlot(slot).isEmpty()) player.setItemSlot(slot, piece.copy());
            else if (!inventory.add(piece.copy())) player.drop(piece.copy(), false, Prediction.SERVER_ONLY);
        }
    }

    private static boolean has(ServerPlayer player, ItemStack piece) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (same(inventory.getItem(slot), piece)) return true;
        }
        return same(player.containerMenu.getCarried(), piece);
    }

    private static boolean same(ItemStack stack, ItemStack piece) {
        return stack.is(piece.getItem()) && ItemMarks.classArmor(stack).equals(ItemMarks.classArmor(piece));
    }

    private static int find(Inventory inventory, ItemStack piece) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (old(inventory.getItem(slot), piece)) return slot;
        }
        return -1;
    }

    /** One of the same kind that nobody has made anything of. */
    private static boolean old(ItemStack stack, ItemStack piece) {
        return stack.is(piece.getItem()) && !stack.has(DataComponents.CUSTOM_DATA) && !stack.isEnchanted();
    }
}
