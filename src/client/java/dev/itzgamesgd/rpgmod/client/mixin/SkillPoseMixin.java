package dev.itzgamesgd.rpgmod.client.mixin;

import dev.itzgamesgd.rpgmod.client.combat.fight.SkillPoses;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A player's body goes through a skill as the weapon does (decision 0101). */
@Mixin(PlayerModel.class)
public abstract class SkillPoseMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void rpgmod$skill(AvatarRenderState state, CallbackInfo info) {
        SkillPoses.pose((HumanoidModel<?>) (Object) this, state.id);
    }
}
