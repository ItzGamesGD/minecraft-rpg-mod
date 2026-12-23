package dev.itzgamesgd.rpgmod.gear.mixin;

import dev.itzgamesgd.rpgmod.gear.bound.BoundItems;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A bundle in the pack is still not the player's inventory. */
@Mixin(BundleContents.class)
abstract class BundleContentsMixin {
    @Inject(method = "canItemBeInBundle", at = @At("HEAD"), cancellable = true)
    private static void rpgmod$noBoundItems(ItemStack stack, CallbackInfoReturnable<Boolean> info) {
        if (BoundItems.isBound(stack)) info.setReturnValue(false);
    }
}
