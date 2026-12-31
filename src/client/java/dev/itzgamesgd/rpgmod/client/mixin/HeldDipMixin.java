package dev.itzgamesgd.rpgmod.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The class weapon does not sink out of view after a strike into the air, or its own cut (see HeldCutMixin) would go on below the picture. */
@Mixin(FirstPersonHandsAndItems.class)
public abstract class HeldDipMixin {
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getItemSwapScale(F)F"))
    private float rpgmod$stay(float scale, LocalPlayer player) {
        return ItemMarks.classWeapon(player.getMainHandItem()).isPresent() ? 1 : scale;
    }
}
