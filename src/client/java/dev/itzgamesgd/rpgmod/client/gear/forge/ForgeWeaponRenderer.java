package dev.itzgamesgd.rpgmod.client.gear.forge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Renders the player's real 3D weapon model (decision 0092 Blockbench models) floating above the Rune Forge anvil,
 * supporting both gentle idle rotation and interactive mouse-drag inspection.
 */
public final class ForgeWeaponRenderer extends PictureInPictureRenderer<ForgeWeaponRenderer.State> {
    private static final int FULL_LIGHT = 0xF000F0;

    public record State(ItemStack stack, float yawDeg, float pitchDeg, float rollDeg, float zoom, float offsetYPx,
                        int x0, int y0, int x1, int y1) implements PictureInPictureRenderState {
        @Override
        public float scale() {
            return Math.max(18.0F, Math.min(x1 - x0, y1 - y0) * 0.62F * zoom);
        }

        @Override
        public ScreenRectangle scissorArea() {
            return null;
        }

        @Override
        public ScreenRectangle bounds() {
            return PictureInPictureRenderState.getBounds(x0, y0, x1, y1, null);
        }
    }

    private final ItemStackRenderState itemState = new ItemStackRenderState();

    @Override
    public Class<State> getRenderStateClass() {
        return State.class;
    }

    @Override
    protected String getTextureLabel() {
        return "rpgmod forge 3d weapon";
    }

    @Override
    protected float getTranslateY(int height, int guiScale) {
        return height / 2.0F;
    }

    @Override
    protected void renderToTexture(State state, PoseStack pose, SubmitNodeCollector collector) {
        if (state.stack().isEmpty()) return;
        Minecraft minecraft = Minecraft.getInstance();
        itemState.clear();
        minecraft.getItemModelResolver().updateForTopItem(
                itemState, state.stack(), ItemDisplayContext.FIXED, minecraft.level, null, 0);
        if (itemState.isEmpty()) return;
        pose.pushPose();
        float s = Math.max(1.0F, state.scale());
        pose.translate(0.0F, state.offsetYPx() / s, 0.0F);
        pose.scale(1.0F, -1.0F, 1.0F);
        pose.rotateDegrees(Axis.XP, state.pitchDeg());
        pose.rotateDegrees(Axis.YP, state.yawDeg());
        pose.rotateDegrees(Axis.ZP, state.rollDeg());
        itemState.submit(pose, collector, FULL_LIGHT, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }
}
