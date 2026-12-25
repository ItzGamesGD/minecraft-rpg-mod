package dev.itzgamesgd.rpgmod.client.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaves out the word over the crafting slots, which is as dark as the window is now (decision 0066). */
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin {
    @Inject(method = "extractLabels", at = @At("HEAD"), cancellable = true)
    private void rpgmod$noLabel(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo info) {
        info.cancel();
    }
}
