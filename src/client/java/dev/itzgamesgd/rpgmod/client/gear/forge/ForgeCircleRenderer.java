package dev.itzgamesgd.rpgmod.client.gear.forge;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.resources.Identifier;

/**
 * Renders the perspective-tilted 3-layer arcane floor magic circle ({@code circle_core}, {@code ring1..3})
 * beneath the blacksmith anvil using true GPU additive blending plus a soft bloom pass.
 */
public final class ForgeCircleRenderer extends PictureInPictureRenderer<ForgeCircleRenderer.State> {
    private static final Identifier CORE = RpgIds.id("textures/gui/forge/circle_core.png");
    private static final Identifier RING1 = RpgIds.id("textures/gui/forge/ring1.png");
    private static final Identifier RING2 = RpgIds.id("textures/gui/forge/ring2.png");
    private static final Identifier RING3 = RpgIds.id("textures/gui/forge/ring3.png");
    private static final Identifier EMBER = RpgIds.id("textures/gui/forge/ember_soft.png");
    private static final float TILT_DEG = 64.0F;

    public record State(
            float spinCore, float spin1, float spin2, float spin3,
            float alphaCore, float alpha1, float alpha2, float alpha3,
            int colorCore, int color1, int color2, int color3,
            float bloomBoost,
            int x0, int y0, int x1, int y1
    ) implements PictureInPictureRenderState {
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
        return "rpgmod forge floor circle";
    }

    @Override
    protected float getTranslateY(int height, int guiScale) {
        return height / 2.0F;
    }

    @Override
    protected void renderToTexture(State s, PoseStack pose, SubmitNodeCollector collector) {
        float baseR = Math.min((s.x1() - s.x0()) * 0.44F, (s.y1() - s.y0()) * 0.86F);
        if (baseR <= 4.0F) return;
        ForgeAdditiveQuads.base(pose, collector, (s.x1() - s.x0()) * 0.5F, (s.y1() - s.y0()) * 0.5F);

        // Soft floor under-glow bloom ellipse anchored beneath the anvil
        float underGlow = Math.min(0.65F, (s.alphaCore() * 0.35F + s.alpha1() * 0.25F) * (0.65F + 0.35F * s.bloomBoost()));
        ForgeAdditiveQuads.floorPlane(pose, collector, EMBER, baseR * 0.96F, 0.0F, TILT_DEG, s.color1(), underGlow, -0.4F);

        // Layer 0: Core arcane seal + soft wider bloom duplicate
        if (s.alphaCore() > 0.01F) {
            ForgeAdditiveQuads.floorPlane(pose, collector, CORE, baseR * 0.50F, s.spinCore(), TILT_DEG, s.colorCore(), s.alphaCore() * 0.32F * s.bloomBoost(), -0.3F);
            ForgeAdditiveQuads.floorPlane(pose, collector, CORE, baseR * 0.44F, s.spinCore(), TILT_DEG, s.colorCore(), s.alphaCore(), -0.25F);
        }
        // Layer 1: Inner rune band + bloom
        if (s.alpha1() > 0.01F) {
            ForgeAdditiveQuads.floorPlane(pose, collector, RING1, baseR * 0.72F, s.spin1(), TILT_DEG, s.color1(), s.alpha1() * 0.34F * s.bloomBoost(), -0.2F);
            ForgeAdditiveQuads.floorPlane(pose, collector, RING1, baseR * 0.66F, s.spin1(), TILT_DEG, s.color1(), s.alpha1(), -0.15F);
        }
        // Layer 2: Middle star-web rune band + bloom
        if (s.alpha2() > 0.01F) {
            ForgeAdditiveQuads.floorPlane(pose, collector, RING2, baseR * 0.92F, s.spin2(), TILT_DEG, s.color2(), s.alpha2() * 0.34F * s.bloomBoost(), -0.1F);
            ForgeAdditiveQuads.floorPlane(pose, collector, RING2, baseR * 0.86F, s.spin2(), TILT_DEG, s.color2(), s.alpha2(), -0.05F);
        }
        // Layer 3: Grand outer celestial filigree ring + bloom
        if (s.alpha3() > 0.01F) {
            ForgeAdditiveQuads.floorPlane(pose, collector, RING3, baseR * 1.07F, s.spin3(), TILT_DEG, s.color3(), s.alpha3() * 0.32F * s.bloomBoost(), 0.0F);
            ForgeAdditiveQuads.floorPlane(pose, collector, RING3, baseR * 1.01F, s.spin3(), TILT_DEG, s.color3(), s.alpha3(), 0.05F);
        }
    }
}
