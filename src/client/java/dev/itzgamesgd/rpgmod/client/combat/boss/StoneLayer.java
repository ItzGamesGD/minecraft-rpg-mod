package dev.itzgamesgd.rpgmod.client.combat.boss;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;

/** Clusters of violet stone on a person's shoulders, back, arm and head (decision 0072). They glow on their own. */
final class StoneLayer extends RenderLayer<BossRenderState, BossModel> {
    private static final int FULL_LIGHT = 0xF000F0;

    StoneLayer(RenderLayerParent<BossRenderState, BossModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light, BossRenderState state, float yaw, float pitch) {
        if (state.grown.isEmpty() || state.isInvisible) return;
        BossModel model = getParentModel();
        // In pixels of the part it grows on: x to its left, y down, z to the back. Then how far it leans, and its size.
        grow(pose, collector, state, model.body, 5.5F, 0.5F, 0, 0, 38, 0.75F);
        grow(pose, collector, state, model.body, -5.5F, 0.5F, 0, 0, -38, 0.6F);
        grow(pose, collector, state, model.body, 1.5F, 3, 2, -65, 12, 0.7F);
        grow(pose, collector, state, model.body, -2, 7, 2, -75, -15, 0.5F);
        grow(pose, collector, state, model.rightArm, -2.5F, 3, 0, 0, -80, 0.5F);
        grow(pose, collector, state, model.rightArm, -2.5F, 7, 0, 0, -95, 0.4F);
        grow(pose, collector, state, model.head, 3, -7, 0, -10, 25, 0.45F);
    }

    private static void grow(PoseStack pose, SubmitNodeCollector collector, BossRenderState state, ModelPart on, float x, float y, float z, float back, float side, float size) {
        pose.pushPose();
        on.translateAndRotate(pose);
        pose.translate(x / 16, y / 16, z / 16);
        pose.rotateDegrees(Axis.ZP, side);
        pose.rotateDegrees(Axis.XP, back);
        // A block stands on its lower side, and a body's y points down.
        pose.scale(size, -size, size);
        pose.translate(-0.5F, 0, -0.5F);
        state.grown.submit(pose, collector, FULL_LIGHT, LivingEntityRenderer.getOverlayCoords(state, 0), state.outlineColor);
        pose.popPose();
    }
}
