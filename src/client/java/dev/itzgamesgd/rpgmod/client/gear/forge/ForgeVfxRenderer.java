package dev.itzgamesgd.rpgmod.client.gear.forge;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Renders foreground additive VFX over the Rune Forge stage: ambient drifting forge embers, weapon arcane/heat aura,
 * swinging radiant hammer, radial molten sparks, localized impact flash, and breakthrough ascending light pillar.
 */
public final class ForgeVfxRenderer extends PictureInPictureRenderer<ForgeVfxRenderer.State> {
    private static final Identifier SPARKS = RpgIds.id("textures/gui/forge/vfx_sparks.png");
    private static final Identifier FLASH = RpgIds.id("textures/gui/forge/vfx_flash.png");
    private static final Identifier PILLAR = RpgIds.id("textures/gui/forge/vfx_pillar.png");
    private static final Identifier HAMMER = RpgIds.id("textures/gui/forge/hammer_strike.png");
    private static final Identifier EMBER = RpgIds.id("textures/gui/forge/ember_soft.png");

    public record State(
            float timeSec,
            float weaponRelX, float weaponRelY, float weaponRadius,
            int gradeColor, int runeColor, float gradeRichness,
            float presence,
            float heatIntensity,
            float hammerAlpha, float hammerRelX, float hammerRelY, float hammerSize, float hammerRotDeg,
            float sparksAlpha, float sparksRadius, float sparksRotDeg, int sparksColor,
            float flashAlpha, float flashRadius, int flashColor,
            float pillarAlpha, float pillarWidth, float pillarHeight, int pillarColor,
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
        return "rpgmod forge foreground vfx";
    }

    @Override
    protected float getTranslateY(int height, int guiScale) {
        return height / 2.0F;
    }

    @Override
    protected void renderToTexture(State s, PoseStack pose, SubmitNodeCollector collector) {
        if (s.presence() <= 0.01F) return;
        float halfW = (s.x1() - s.x0()) * 0.5F;
        float halfH = (s.y1() - s.y0()) * 0.5F;

        // 1. Localized weapon arcane aura + blade-center heat glow during enhance (never full-screen!)
        float idleAura = (0.16F + 0.16F * s.gradeRichness() + 0.04F * Mth.sin(s.timeSec() * 2.4F)) * s.presence();
        ForgeAdditiveQuads.quad(pose, collector, EMBER, s.weaponRelX(), s.weaponRelY(),
                s.weaponRadius() * 1.15F, s.weaponRadius() * 1.15F, 0.0F, s.runeColor(), idleAura, -0.35F);

        if (s.heatIntensity() > 0.01F) {
            // Soft outer warm molten bloom + brighter concentrated blade-center glow
            ForgeAdditiveQuads.quad(pose, collector, EMBER, s.weaponRelX(), s.weaponRelY(),
                    s.weaponRadius() * 1.25F, s.weaponRadius() * 1.25F, 0.0F, 0xFF8C2A, s.heatIntensity() * 0.55F, -0.30F);
            ForgeAdditiveQuads.quad(pose, collector, EMBER, s.weaponRelX(), s.weaponRelY(),
                    s.weaponRadius() * 0.65F, s.weaponRadius() * 0.65F, 0.0F, 0xFFE6A8, s.heatIntensity() * 0.85F, -0.25F);
        }

        // 2. Ambient rising forge embers & arcane motes (count & richness climb from E to S)
        int emberCount = 10 + Math.round(s.gradeRichness() * 16.0F);
        for (int i = 0; i < emberCount; i++) {
            float seed = i * 1.618034F;
            float cycle = (s.timeSec() * (0.20F + (i % 5) * 0.045F) + seed * 0.37F) % 1.0F;
            float spread = ((i * 73 % 100) / 100.0F - 0.5F) * 2.0F;
            float px = spread * halfW * 0.82F + Mth.sin(s.timeSec() * 1.4F + seed * 4.0F) * 7.0F;
            float py = halfH * 0.72F - cycle * halfH * 1.42F;
            float fade = Mth.sin(cycle * Mth.PI) * s.presence();
            boolean arcane = (i % 3 == 0) && (s.gradeRichness() >= 0.25F || i % 6 == 0);
            int col = arcane ? s.runeColor() : (i % 2 == 0 ? 0xFF9C38 : 0xFFD47A);
            float r = (2.2F + (i % 3) * 1.4F) * (0.75F + 0.45F * s.gradeRichness());
            float a = fade * (arcane ? 0.52F : 0.62F);
            ForgeAdditiveQuads.quad(pose, collector, EMBER, px, py, r * 2.2F, r * 2.2F, 0.0F, col, a * 0.35F, -0.20F);
            ForgeAdditiveQuads.quad(pose, collector, EMBER, px, py, r, r, 0.0F, col, a, -0.18F);
        }

        // 3. Breakthrough ascending vertical light pillar + wide soft bloom pass
        if (s.pillarAlpha() > 0.01F) {
            float pw = s.pillarWidth() * 0.5F;
            float ph = s.pillarHeight() * 0.5F;
            ForgeAdditiveQuads.quad(pose, collector, PILLAR, s.weaponRelX(), 0.0F,
                    pw * 1.65F, ph, 0.0F, s.pillarColor(), s.pillarAlpha() * 0.38F, -0.10F);
            ForgeAdditiveQuads.quad(pose, collector, PILLAR, s.weaponRelX(), 0.0F,
                    pw, ph, 0.0F, s.pillarColor(), s.pillarAlpha(), -0.05F);
        }

        // 4. Radial molten sparks burst on hammer impact / breakthrough peak
        if (s.sparksAlpha() > 0.01F) {
            ForgeAdditiveQuads.quad(pose, collector, SPARKS, s.weaponRelX(), s.weaponRelY(),
                    s.sparksRadius() * 1.15F, s.sparksRadius() * 1.15F, s.sparksRotDeg(), s.sparksColor(), s.sparksAlpha() * 0.35F, 0.05F);
            ForgeAdditiveQuads.quad(pose, collector, SPARKS, s.weaponRelX(), s.weaponRelY(),
                    s.sparksRadius(), s.sparksRadius(), s.sparksRotDeg(), s.sparksColor(), s.sparksAlpha(), 0.10F);
        }

        // 5. Localized celestial impact flash (clamped around weapon, never full-screen)
        if (s.flashAlpha() > 0.01F) {
            ForgeAdditiveQuads.quad(pose, collector, FLASH, s.weaponRelX(), s.weaponRelY(),
                    s.flashRadius() * 1.25F, s.flashRadius() * 1.25F, s.timeSec() * 14.0F, s.flashColor(), s.flashAlpha() * 0.38F, 0.15F);
            ForgeAdditiveQuads.quad(pose, collector, FLASH, s.weaponRelX(), s.weaponRelY(),
                    s.flashRadius(), s.flashRadius(), -s.timeSec() * 10.0F, s.flashColor(), s.flashAlpha(), 0.20F);
        }

        // 6. Radiant celestial light hammer swinging down onto weapon
        if (s.hammerAlpha() > 0.01F) {
            float hr = s.hammerSize() * 0.5F;
            ForgeAdditiveQuads.quad(pose, collector, HAMMER, s.hammerRelX(), s.hammerRelY(),
                    hr * 1.12F, hr * 1.12F, s.hammerRotDeg(), 0xFFD98A, s.hammerAlpha() * 0.34F, 0.25F);
            ForgeAdditiveQuads.quad(pose, collector, HAMMER, s.hammerRelX(), s.hammerRelY(),
                    hr, hr, s.hammerRotDeg(), 0xFFF4D6, s.hammerAlpha(), 0.30F);
        }
    }
}
