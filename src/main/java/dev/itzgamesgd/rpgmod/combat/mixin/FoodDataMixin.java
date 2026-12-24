package dev.itzgamesgd.rpgmod.combat.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** There is no hunger (decision 0046): always full, and neither healing nor starving by it. {@code Vitals} heals instead. */
@Mixin(FoodData.class)
abstract class FoodDataMixin {
    @Shadow
    private int foodLevel;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void rpgmod$neverHungry(ServerPlayer player, CallbackInfo ci) {
        foodLevel = 20;
        ci.cancel();
    }
}
