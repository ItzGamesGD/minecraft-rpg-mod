package dev.itzgamesgd.rpgmod.client.mixin;

import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** The names over the slots are light where the window is dark (decision 0074). The game writes them in dark gray. */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
    @ModifyConstant(method = "extractLabels", constant = @Constant(intValue = 0xFF404040))
    private int rpgmod$light(int color) {
        return (Object) this instanceof ContainerScreen || (Object) this instanceof CraftingScreen ? RpgStyle.ACCENT : color;
    }
}
