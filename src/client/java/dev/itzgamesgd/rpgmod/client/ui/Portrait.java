package dev.itzgamesgd.rpgmod.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Head and shoulders of someone in the world, looking out of a frame, a little to the side. */
public final class Portrait {
    private Portrait() {
    }

    /** @param size how many pixels one block is */
    public static void draw(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int size, LivingEntity entity) {
        EntityRenderState state = state(entity);
        state.nameTag = null;
        state.shadowPieces.clear();
        if (state instanceof LivingEntityRenderState living) {
            living.bodyRot = 180 + 18;
            living.yRot = -8;
            living.xRot = 0;
            living.deathTime = 0;
            living.hasRedOverlay = false;
        }
        // The middle of the picture is at eye height.
        Vector3f middle = new Vector3f(0, entity.getEyeHeight() - 0.12F, 0);
        graphics.entity(state, size, middle, new Quaternionf().rotateZ(Mth.PI), new Quaternionf(), x, y, x + width, y + height);
    }

    private static <T extends LivingEntity> EntityRenderState state(T entity) {
        return Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity).createRenderState(entity, 1.0F);
    }
}
