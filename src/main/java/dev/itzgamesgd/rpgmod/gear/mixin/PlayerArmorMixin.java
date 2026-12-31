package dev.itzgamesgd.rpgmod.gear.mixin;

import dev.itzgamesgd.rpgmod.gear.GearModule;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The class armor lessens a blow in percent, after what the game's own armor points did (decision 0096), and the core in it
 * may lessen it further or keep the player on their feet (0097). There are no events for these.
 */
@Mixin(LivingEntity.class)
abstract class PlayerArmorMixin {
    @Inject(method = "getDamageAfterArmorAbsorb", at = @At("RETURN"), cancellable = true)
    private void rpgmod$blunt(DamageSource source, float amount, CallbackInfoReturnable<Float> info) {
        if ((Object) this instanceof ServerPlayer player && GearModule.cores() != null) {
            info.setReturnValue(GearModule.cores().blunt(player, source, GearModule.armor().blunt(player, source, info.getReturnValueF())));
        }
    }

    @Inject(method = "knockback(DDDLnet/minecraft/world/damagesource/DamageSource;FZ)V", at = @At("HEAD"), cancellable = true)
    private void rpgmod$standFirm(double strength, double x, double z, DamageSource source, float damage, boolean blocked, CallbackInfo info) {
        if (strength > 0 && (Object) this instanceof ServerPlayer player && GearModule.cores() != null && GearModule.cores().steady(player)) info.cancel();
    }
}
