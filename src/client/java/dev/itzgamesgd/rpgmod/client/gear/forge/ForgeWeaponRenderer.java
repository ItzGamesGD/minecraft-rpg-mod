package dev.itzgamesgd.rpgmod.client.gear.forge;

import com.mojang.blaze3d.platform.Lighting;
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
import net.minecraft.world.phys.AABB;

/**
 * Renders the player's real 3D weapon model (decision 0092 Blockbench models) floating above the Rune Forge anvil,
 * supporting both gentle idle rotation and interactive mouse-drag inspection.
 */
public final class ForgeWeaponRenderer extends PictureInPictureRenderer<ForgeWeaponRenderer.State> {
    private static final int FULL_LIGHT = 0xF000F0;
    /** From the middle of the block its model is drawn in to the middle of the sword. */
    public static final float MIDDLE = 0.24F;
    /** From the middle of the sword to the middle of its blade, in blocks. */
    public static final float BLADE = 0.22F;
    /** The longest a sword is drawn, in blocks. The swords of runes are longer, and would lie on the buttons beside them. */
    private static final float LONGEST = 1.5F;

    /**
     * How the sword is held in the scene. Its blade runs up from the grip in its own model.
     *
     * @param lean  turns the whole picture, as the face of the anvil leans
     * @param roll  0 stands it on its grip, 90 lays the tip to the left
     * @param middle from the middle of the block its model is drawn in to its own middle; 0 for what is no sword, and every other is measured
     * @param pixelsPerBlock how large it is
     * @param offX  how far its middle is from the middle of the picture
     */
    public record State(ItemStack stack, float lean, float yaw, float pitch, float roll, float middle, float pixelsPerBlock, float offX, float offY,
                        int x0, int y0, int x1, int y1) implements PictureInPictureRenderState {
        @Override
        public float scale() {
            return Math.max(12.0F, pixelsPerBlock);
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
                itemState, state.stack(), ItemDisplayContext.NONE, minecraft.level, null, 0);
        if (itemState.isEmpty()) return;
        minecraft.gameRenderer.lighting().setupFor(Lighting.Entry.ITEMS_3D);
        float middle = state.middle();
        float fits = 1;
        if (middle != 0) {
            AABB whole = itemState.getModelBoundingBox();
            middle = (float) whole.getCenter().y;
            fits = Math.min(1, LONGEST / (float) whole.getYsize());
        }
        pose.pushPose();
        float s = state.scale();
        pose.translate(state.offX() / s, state.offY() / s, 0.0F);
        // Down is up in a window. Turned over, not mirrored: in a mirror one sees the inside of everything.
        pose.scale(fits, -fits, -fits);
        pose.rotateDegrees(Axis.ZP, state.lean());
        pose.rotateDegrees(Axis.YP, state.yaw());
        pose.rotateDegrees(Axis.XP, state.pitch());
        pose.rotateDegrees(Axis.ZP, state.roll());
        pose.translate(0.0F, -middle, 0.0F);
        itemState.submit(pose, collector, FULL_LIGHT, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }
}
