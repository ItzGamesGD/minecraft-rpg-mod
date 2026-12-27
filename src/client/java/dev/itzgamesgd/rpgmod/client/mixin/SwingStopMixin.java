package dev.itzgamesgd.rpgmod.client.mixin;

import dev.itzgamesgd.rpgmod.client.combat.fight.Impacts;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The player's own arm stops for a moment in whatever it strikes (decision 0082). */
@Mixin(LivingEntity.class)
public abstract class SwingStopMixin {
    @Inject(method = "getSwingAnimation", at = @At("RETURN"), cancellable = true)
    private void rpgmod$stop(float partialTick, CallbackInfoReturnable<Float> info) {
        if ((Object) this == Minecraft.getInstance().player) info.setReturnValue(Impacts.swing(info.getReturnValue()));
    }
}
