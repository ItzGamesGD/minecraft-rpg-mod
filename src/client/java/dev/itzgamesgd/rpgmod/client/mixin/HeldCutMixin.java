package dev.itzgamesgd.rpgmod.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.itzgamesgd.rpgmod.client.combat.fight.HeldCut;
import dev.itzgamesgd.rpgmod.client.combat.fight.HeldHand;
import dev.itzgamesgd.rpgmod.client.combat.fight.SkillPoses;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** In one's own view the class weapon cuts across it (decision 0092). The game's own swing takes an upright model below the picture. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class HeldCutMixin {
    @WrapOperation(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;swingArm(FLcom/mojang/blaze3d/vertex/PoseStack;ILnet/minecraft/world/entity/HumanoidArm;)V"))
    private void rpgmod$cut(FirstPersonHandsAndItemsRenderer hands, float swing, PoseStack pose, int side, HumanoidArm arm, Operation<Void> vanilla, @Local(argsOnly = true) ItemStack held) {
        if (ItemMarks.classWeapon(held).isPresent() && SkillPoses.busy()) return;
        if (ItemMarks.classWeapon(held).isPresent()) HeldCut.apply(pose, swing, side);
        else vanilla.call(hands, swing, pose, side, arm);
    }

    /** A skill moves it from where it rests, whether the game thinks that the arm swings or not (decision 0101). */
    @WrapOperation(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;applyItemArmTransform(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V"))
    private void rpgmod$skill(FirstPersonHandsAndItemsRenderer hands, PoseStack pose, HumanoidArm arm, float height, Operation<Void> vanilla, @Local(argsOnly = true) ItemStack held) {
        HeldHand.begins(pose);
        vanilla.call(hands, pose, arm, height);
        if (ItemMarks.classWeapon(held).isPresent()) SkillPoses.held(pose, arm == HumanoidArm.RIGHT ? 1 : -1);
    }

    /** And there is a hand around it. */
    @WrapOperation(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
    private void rpgmod$hand(ItemStackRenderState item, PoseStack pose, SubmitNodeCollector collector, int light, int overlay, int outline, Operation<Void> vanilla,
                             @Local(argsOnly = true) ItemStack held, @Local(argsOnly = true) InteractionHand hand) {
        Player player = Minecraft.getInstance().player;
        if (player != null && ItemMarks.classWeapon(held).isPresent()) HeldHand.draw(pose, collector, light, hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite());
        vanilla.call(item, pose, collector, light, overlay, outline);
    }
}
