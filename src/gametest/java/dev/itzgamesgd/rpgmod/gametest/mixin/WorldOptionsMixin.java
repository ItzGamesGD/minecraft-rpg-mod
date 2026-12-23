package dev.itzgamesgd.rpgmod.gametest.mixin;

import net.minecraft.world.level.levelgen.WorldOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Test runs only: the GameTest server makes its worlds without structures, and decision 0015 needs them. */
@Mixin(WorldOptions.class)
abstract class WorldOptionsMixin {
    @Inject(method = "generateStructures", at = @At("HEAD"), cancellable = true)
    private void rpgmodGametest$withStructures(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(true);
    }
}
