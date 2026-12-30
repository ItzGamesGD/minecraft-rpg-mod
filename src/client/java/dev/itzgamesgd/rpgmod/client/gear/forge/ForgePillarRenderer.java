package dev.itzgamesgd.rpgmod.client.gear.forge;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.resources.Identifier;

/** The pillar of light of a breakthrough. It stands behind the sword and the title, so it is a picture of its own. */
public final class ForgePillarRenderer extends PictureInPictureRenderer<ForgePillarRenderer.State> {
    private static final Identifier PILLAR = RpgIds.id("textures/gui/forge/vfx_pillar.png");

    public record State(float alpha, float width, int color, int x0, int y0, int x1, int y1) implements PictureInPictureRenderState {
        @Override
        public float scale() {
            return 1.0F;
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

    @Override
    public Class<State> getRenderStateClass() {
        return State.class;
    }

    @Override
    protected String getTextureLabel() {
        return "rpgmod forge pillar";
    }

    @Override
    protected float getTranslateY(int height, int guiScale) {
        return height / 2.0F;
    }

    @Override
    protected void renderToTexture(State s, PoseStack pose, SubmitNodeCollector collector) {
        float halfW = (s.x1() - s.x0()) * 0.5F;
        float halfH = (s.y1() - s.y0()) * 0.5F;
        ForgeAdditiveQuads.base(pose, collector, halfW, halfH);
        ForgeAdditiveQuads.quad(pose, collector, PILLAR, 0.0F, 0.0F, s.width() * 0.85F, halfH, 0.0F, s.color(), s.alpha() * 0.40F, -0.10F);
        ForgeAdditiveQuads.quad(pose, collector, PILLAR, 0.0F, 0.0F, s.width() * 0.5F, halfH, 0.0F, s.color(), s.alpha(), -0.05F);
    }
}
