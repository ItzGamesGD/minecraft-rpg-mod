package dev.itzgamesgd.rpgmod.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.itzgamesgd.rpgmod.client.combat.fight.SkillPoses;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game holds everything square to the arm. In a skill a player's hand turns, or no edge would go ahead (decision 0101). */
@Mixin(ItemInHandLayer.class)
public abstract class SkillHandMixin {
    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
    private void rpgmod$hand(ArmedEntityRenderState state, ItemStackRenderState item, ItemStack stack, HumanoidArm arm, PoseStack pose, SubmitNodeCollector nodes, int light, CallbackInfo info) {
        if (state instanceof AvatarRenderState avatar && arm == state.mainArm) SkillPoses.hand(pose, avatar.id);
    }
}
