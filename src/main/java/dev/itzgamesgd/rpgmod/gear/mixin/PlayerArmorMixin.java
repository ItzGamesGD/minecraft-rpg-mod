package dev.itzgamesgd.rpgmod.gear.mixin;

import dev.itzgamesgd.rpgmod.gear.GearModule;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The class armor lessens a blow in percent, after what the game's own armor points did (decision 0096). There is no event for it. */
@Mixin(LivingEntity.class)
abstract class PlayerArmorMixin {
    @Inject(method = "getDamageAfterArmorAbsorb", at = @At("RETURN"), cancellable = true)
    private void rpgmod$blunt(DamageSource source, float amount, CallbackInfoReturnable<Float> info) {
        if ((Object) this instanceof ServerPlayer player && GearModule.armor() != null) {
            info.setReturnValue(GearModule.armor().blunt(player, source, info.getReturnValueF()));
        }
    }
}
