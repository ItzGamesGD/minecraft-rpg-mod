package dev.itzgamesgd.rpgmod.combat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The class weapon leaves a light of its own in the air (decision 0082), which the game's grey crescent and dark hearts would cover, and has its own sounds (decision 0083). */
@Mixin(Player.class)
abstract class BlowLookMixin {
    @WrapOperation(method = {"doSweepAttack", "damageStatsAndHearts"}, require = 2,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;sendParticles(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I"))
    private int rpgmod$onlyItsOwnLight(ServerLevel level, ParticleOptions particle, double x, double y, double z, int count, double dx, double dy, double dz, double speed, Operation<Integer> original) {
        if (ItemMarks.classWeapon(((Player) (Object) this).getMainHandItem()).isPresent()) return 0;
        return original.call(level, particle, x, y, z, count, dx, dy, dz, speed);
    }

    /** Everything that is played this way is part of an attack. */
    @Inject(method = "playServerSideSound", at = @At("HEAD"), cancellable = true)
    private void rpgmod$onlyItsOwnSounds(SoundEvent sound, CallbackInfo ci) {
        if (ItemMarks.classWeapon(((Player) (Object) this).getMainHandItem()).isPresent()) ci.cancel();
    }
}
