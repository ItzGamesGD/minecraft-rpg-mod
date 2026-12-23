package dev.itzgamesgd.rpgmod.gear.mixin;

import dev.itzgamesgd.rpgmod.gear.bound.BoundItems;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Death empties the inventory onto the ground. Bound items are taken out for that moment and put back. */
@Mixin(Inventory.class)
abstract class InventoryMixin {
    @Unique
    private final Map<Integer, ItemStack> rpgmod$held = new LinkedHashMap<>();

    @Inject(method = "dropAll", at = @At("HEAD"))
    private void rpgmod$setAside(CallbackInfo info) {
        Inventory inventory = (Inventory) (Object) this;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (BoundItems.isBound(inventory.getItem(slot))) rpgmod$held.put(slot, inventory.removeItemNoUpdate(slot));
        }
    }

    @Inject(method = "dropAll", at = @At("TAIL"))
    private void rpgmod$putBack(CallbackInfo info) {
        Inventory inventory = (Inventory) (Object) this;
        rpgmod$held.forEach(inventory::setItem);
        rpgmod$held.clear();
    }
}
