package dev.itzgamesgd.rpgmod.gear.mixin;

import dev.itzgamesgd.rpgmod.gear.bound.BoundItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The drop key, and any other way the game has of throwing an item out of a player's hands. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
    @Inject(method = "drop(Z)V", at = @At("HEAD"), cancellable = true)
    private void rpgmod$keepSelected(boolean all, CallbackInfo info) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (!BoundItems.isBound(player.getInventory().getSelectedItem())) return;
        info.cancel();
        BoundItems.tell(player);
        // The client already took it out of its hand.
        player.containerMenu.sendAllDataToRemote();
    }

    /** A safety net: thrown by anything else, it goes back into the inventory if there is room. */
    @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/util/Prediction;)Lnet/minecraft/world/entity/item/ItemEntity;",
            at = @At("HEAD"), cancellable = true)
    private void rpgmod$putBack(ItemStack stack, boolean thrown, Prediction prediction, CallbackInfoReturnable<ItemEntity> info) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (!BoundItems.isBound(stack) || !player.isAlive() || player.getInventory().getFreeSlot() < 0) return;
        player.getInventory().add(stack.copy());
        player.containerMenu.sendAllDataToRemote();
        info.setReturnValue(null);
    }

    /** With no room it falls at the owner's feet, where nobody else can take it and it does not vanish. */
    @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/util/Prediction;)Lnet/minecraft/world/entity/item/ItemEntity;",
            at = @At("RETURN"))
    private void rpgmod$onlyTheOwner(ItemStack stack, boolean thrown, Prediction prediction, CallbackInfoReturnable<ItemEntity> info) {
        ItemEntity item = info.getReturnValue();
        if (item != null && BoundItems.isBound(item.getItem())) {
            item.setTarget(((ServerPlayer) (Object) this).getUUID());
            item.setUnlimitedLifetime();
        }
    }
}
