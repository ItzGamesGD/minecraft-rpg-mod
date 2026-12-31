package dev.itzgamesgd.rpgmod.client.mixin;

import dev.itzgamesgd.rpgmod.client.combat.skill.SkillKeys;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The key to use something is also that of the first skill (decision 0101), which only gets the clicks that nothing else has a use for. */
@Mixin(Minecraft.class)
public abstract class UseKeyMixin {
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void rpgmod$third(CallbackInfo info) {
        if (SkillKeys.holdsUse((Minecraft) (Object) this)) info.cancel();
    }

    /** After whoever and whatever is there has been asked, and before what is in the hands. */
    @Inject(method = "startUseItem", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;useItem(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"))
    private void rpgmod$first(CallbackInfo info) {
        if (SkillKeys.takesUse((Minecraft) (Object) this)) info.cancel();
    }
}
