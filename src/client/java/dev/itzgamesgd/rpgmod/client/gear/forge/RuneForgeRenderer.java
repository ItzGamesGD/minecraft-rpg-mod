package dev.itzgamesgd.rpgmod.client.gear.forge;

import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import dev.itzgamesgd.rpgmod.gear.smithing.WeaponState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * Full-screen "룬 대장간 (Rune Forge)" scene renderer combining a dark-fantasy blacksmith anvil with a
 * 3-layer perspective-tilted arcane floor magic circle, 9-slice obsidian-iron side panels, and additive VFX.
 */
public final class RuneForgeRenderer {
    private static final Identifier BG = RpgIds.id("forge/forge_bg");
    private static final Identifier PANEL = RpgIds.id("forge/panel");
    private static final Identifier TITLE_BAR = RpgIds.id("forge/title_bar");
    private static final Identifier ANVIL = RpgIds.id("forge/anvil");
    private static final Identifier EMBLEM = RpgIds.id("forge/emblem");
    private static final Identifier GEM_EMPTY = RpgIds.id("forge/gem_empty");
    private static final Identifier GEM_FILLED = RpgIds.id("forge/gem_filled");

    private static final String[] RUNE_GLYPHS = {"ᚠ", "ᚢ", "ᚦ", "ᚨ", "ᚱ", "ᚲ", "ᚷ", "ᚹ", "ᚺ", "ᚾ", "ᛁ", "ᛃ"};
    private static final int ARCANE_VIOLET = 0xB874FF;
    private static final int WARM_GOLD = 0xFFCE6A;
    private static final int TEXT_GOLD = 0xFFF2D492;
    private static final int TEXT_CREAM = 0xFFF5EFE6;
    private static final int TEXT_MUTED = 0xFFB8AFC4;
    private static final int TEXT_ENOUGH = 0xFF7BE8A6;
    private static final int TEXT_LACKING = 0xFFFF7A7A;

    private RuneForgeRenderer() {
    }

    /**
     * Draws the atmospheric forge workshop backdrop (fading in over the blurred world), flickering warm hearth glow,
     * and the 3-layer perspective floor magic circle cleanly behind the anvil.
     */
    public static void drawBackdrop(GuiGraphicsExtractor graphics, ForgeLayout layout, SmithingView view,
                                    ForgeAnimation anim, float timeSec, boolean buttonHovered) {
        float presence = anim.presence();
        if (presence <= 0.005F) return;

        ForgeGrade displayGrade = displayGrade(view, anim);
        float bgFade = easeOutCubic(Mth.clamp(presence / 0.36F, 0.0F, 1.0F));

        // 1. Dark atmospheric base tint so edges feel rich even on bright skyboxes
        int baseDim = ARGB.color(Math.round(bgFade * 155.0F), 0x09, 0x07, 0x10);
        graphics.fill(0, 0, layout.screenW(), layout.screenH(), baseDim);

        // 2. Full-bleed forge workshop interior scaled cover-style to preserve 16:9 composition
        int bgAlpha = Math.round(bgFade * (212.0F + 26.0F * displayGrade.richness()));
        int bgW = layout.screenW();
        int bgH = layout.screenH();
        float targetAspect = 16.0F / 9.0F;
        float screenAspect = bgW / (float) Math.max(1, bgH);
        int drawW, drawH, drawX, drawY;
        if (screenAspect > targetAspect) {
            drawW = bgW;
            drawH = Math.round(bgW / targetAspect);
            drawX = 0;
            drawY = (bgH - drawH) / 2;
        } else {
            drawH = bgH;
            drawW = Math.round(bgH * targetAspect);
            drawX = (bgW - drawW) / 2;
            drawY = 0;
        }
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, BG, drawX, drawY, drawW, drawH,
                ARGB.color(bgAlpha, 0xFF, 0xFF, 0xFF));

        // 3. Subtle warm flickering hearth firelight at left/right forge edges + grade-tinted top ambience
        float flicker = 0.86F + 0.14F * Mth.sin(timeSec * 5.2F) * Mth.cos(timeSec * 2.9F);
        int hearthA = Math.round(bgFade * flicker * (28.0F + 22.0F * displayGrade.richness()));
        int edgeW = Math.max(24, layout.screenW() / 7);
        graphics.fillGradient(0, layout.screenH() / 3, edgeW, layout.screenH(),
                ARGB.color(0, 0xFF, 0x7A, 0x22), ARGB.color(hearthA, 0xFF, 0x6E, 0x1E));
        graphics.fillGradient(layout.screenW() - edgeW, layout.screenH() / 3, layout.screenW(), layout.screenH(),
                ARGB.color(0, 0xFF, 0x7A, 0x22), ARGB.color(hearthA, 0xFF, 0x6E, 0x1E));

        // Soft top/bottom vignette for clear hierarchy
        int vigA = Math.round(bgFade * 115.0F);
        graphics.fillGradient(0, 0, layout.screenW(), Math.max(18, layout.screenH() / 6),
                ARGB.color(vigA, 0x07, 0x05, 0x0E), ARGB.color(0, 0x07, 0x05, 0x0E));
        graphics.fillGradient(0, layout.screenH() - Math.max(18, layout.screenH() / 6), layout.screenW(), layout.screenH(),
                ARGB.color(0, 0x07, 0x05, 0x0E), ARGB.color(vigA, 0x07, 0x05, 0x0E));

        // 4. 3-Layer perspective floor magic circle beneath the anvil (draws in ring-by-ring on open!)
        float openCore = easeOutCubic(Mth.clamp((presence - 0.18F) / 0.24F, 0.0F, 1.0F));
        float openR1 = easeOutCubic(Mth.clamp((presence - 0.30F) / 0.24F, 0.0F, 1.0F));
        float openR2 = easeOutCubic(Mth.clamp((presence - 0.44F) / 0.24F, 0.0F, 1.0F));
        float openR3 = easeOutCubic(Mth.clamp((presence - 0.58F) / 0.24F, 0.0F, 1.0F));

        ForgeAnimation.Phase phase = anim.phase();
        float p = anim.progress();
        float levelFrac = Mth.clamp(view.state().level() / (float) Math.max(1, view.maxLevel()), 0.0F, 1.0F);
        float hoverBoost = buttonHovered ? 0.16F : 0.0F;
        float idlePulse = 0.92F + 0.08F * Mth.sin(timeSec * 2.1F);

        int lit = displayGrade.litRings();
        float aCore = (0.48F + 0.38F * displayGrade.sceneEnergy() + hoverBoost) * idlePulse * openCore;
        float a1 = (0.46F + 0.38F * displayGrade.sceneEnergy() + 0.12F * levelFrac + hoverBoost) * idlePulse * openR1;
        float a2 = (lit >= 2 ? (0.42F + 0.40F * displayGrade.richness() + 0.14F * levelFrac) : (0.14F + 0.18F * levelFrac))
                * idlePulse * openR2;
        float a3 = (lit >= 3 ? (0.50F + 0.42F * displayGrade.richness()) : (0.06F + 0.12F * levelFrac))
                * idlePulse * openR3;

        int cCore = blendRgb(ARCANE_VIOLET, displayGrade.highlight(), 0.40F);
        int c1 = blendRgb(ARCANE_VIOLET, displayGrade.runeGlow(), 0.45F);
        int c2 = blendRgb(ARCANE_VIOLET, displayGrade.primary(), 0.35F);
        int c3 = blendRgb(displayGrade.runeGlow(), WARM_GOLD, displayGrade == ForgeGrade.S ? 0.45F : 0.20F);

        float spinSpeed = 1.0F + 0.55F * displayGrade.richness() + (buttonHovered ? 0.35F : 0.0F);
        float bloom = 0.72F + 0.55F * displayGrade.richness() + (buttonHovered ? 0.25F : 0.0F);

        if (phase == ForgeAnimation.Phase.ENHANCING) {
            // Hammer impact ignites inner ring bright arcane violet and ripples outward ring1 -> ring2 -> ring3
            float w1 = pulse(p, 0.26F, 0.52F, 0.88F);
            float w2 = pulse(p, 0.36F, 0.62F, 0.94F);
            float w3 = pulse(p, 0.46F, 0.72F, 0.98F);
            aCore = Math.min(1.15F, aCore + w1 * 0.55F);
            a1 = Math.min(1.20F, a1 + w1 * 0.70F);
            a2 = Math.min(1.15F, a2 + w2 * 0.68F);
            a3 = Math.min(1.05F, a3 + w3 * 0.58F);
            c1 = blendRgb(c1, 0xDFB4FF, w1 * 0.75F);
            c2 = blendRgb(c2, 0xC688FF, w2 * 0.70F);
            c3 = blendRgb(c3, WARM_GOLD, w3 * 0.55F);
            spinSpeed += 1.8F * w1;
            bloom += 0.65F * w1;
        } else if (phase == ForgeAnimation.Phase.BREAKTHROUGH) {
            // All three rings blaze & counter-rotate swiftly in full ascension!
            ForgeGrade toGrade = ForgeGrade.ofTier(anim.toState().tier());
            float ramp = easeOutCubic(Mth.clamp(p / 0.35F, 0.0F, 1.0F));
            float shift = easeOutCubic(Mth.clamp((p - 0.42F) / 0.25F, 0.0F, 1.0F));
            aCore = Math.min(1.25F, 0.78F + 0.45F * ramp);
            a1 = Math.min(1.25F, 0.75F + 0.48F * ramp);
            a2 = Math.min(1.22F, 0.72F + 0.48F * ramp);
            a3 = Math.min(1.18F, 0.68F + 0.48F * ramp);
            int targetCol = blendRgb(ARCANE_VIOLET, toGrade.primary(), shift);
            cCore = blendRgb(0xFFFFFF, toGrade.highlight(), shift * 0.65F);
            c1 = targetCol;
            c2 = blendRgb(ARCANE_VIOLET, toGrade.runeGlow(), shift);
            c3 = blendRgb(WARM_GOLD, toGrade.highlight(), shift);
            spinSpeed += 4.2F * ramp;
            bloom += 0.95F * ramp;
        }

        graphics.guiRenderState.addPicturesInPictureState(new ForgeCircleRenderer.State(
                timeSec * 12.0F * spinSpeed,
                -timeSec * 10.5F * spinSpeed,
                timeSec * 7.5F * spinSpeed,
                -timeSec * 4.8F * spinSpeed,
                aCore, a1, a2, a3,
                cCore, c1, c2, c3,
                bloom,
                layout.circleX(), layout.circleY(),
                layout.circleX() + layout.circleW(), layout.circleY() + layout.circleH()
        ));
    }

    /** Fires existing vanilla & {@link RpgSounds} audio cues timed to the enhance/breakthrough animations. */
    public static void tickSoundCues(ForgeAnimation anim) {
        if (!anim.isPlaying()) return;
        ForgeAnimation.Phase phase = anim.phase();
        if (phase == ForgeAnimation.Phase.ENHANCING) {
            if (anim.consumeCue(0, 0.04F)) playUi(SoundEvents.AMETHYST_BLOCK_STEP, 0.95F, 0.35F);
            if (anim.consumeCue(1, 0.24F)) {
                playUi(SoundEvents.ANVIL_USE, 1.12F, 0.58F);
                playUi(SoundEvents.AMETHYST_BLOCK_CHIME, 1.15F, 0.42F);
            }
            if (anim.consumeCue(2, 0.54F)) playUi(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.32F, 0.45F);
        } else if (phase == ForgeAnimation.Phase.BREAKTHROUGH) {
            if (anim.consumeCue(0, 0.05F)) playUi(SoundEvents.BEACON_ACTIVATE, 1.18F, 0.48F);
            if (anim.consumeCue(1, 0.28F)) playUi(SoundEvents.ANVIL_USE, 0.88F, 0.62F);
            if (anim.consumeCue(2, 0.48F)) {
                playUi(RpgSounds.LEVEL_UP.event(), 1.05F, 0.55F);
                playUi(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.25F, 0.55F);
            }
        }
    }

    private static void playUi(net.minecraft.sounds.SoundEvent event, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
    }

    /**
     * Draws the full-screen Rune Forge foreground scene: anvil, sliding left/right 9-slice panels, ornate title bar,
     * floating/draggable 3D weapon, additive foreground VFX, and crisp outlined impact typography.
     */
    public static void drawScene(GuiGraphicsExtractor graphics, Font font, ForgeLayout layout, SmithingView view,
                                 ForgeAnimation anim, float timeSec, float userYaw, float userPitch,
                                 int mouseX, int mouseY, boolean buttonHovered) {
        float presence = anim.presence();
        if (presence <= 0.005F) return;

        ForgeGrade grade = displayGrade(view, anim);
        ForgeAnimation.Phase phase = anim.phase();
        float p = anim.progress();

        // Transition curves (R5 opening sequence: darken -> panels slide -> circle draws -> weapon settles)
        float uiSlide = 1.0F - easeOutCubic(Mth.clamp((presence - 0.10F) / 0.46F, 0.0F, 1.0F));
        float uiAlphaF = easeOutCubic(Mth.clamp((presence - 0.08F) / 0.36F, 0.0F, 1.0F));
        int uiAlpha = Math.round(uiAlphaF * 255.0F);

        float anvilFade = easeOutCubic(Mth.clamp((presence - 0.16F) / 0.34F, 0.0F, 1.0F));
        float weaponSettle = easeOutCubic(Mth.clamp((presence - 0.38F) / 0.52F, 0.0F, 1.0F));

        // 1. Center Blacksmith Anvil seated over the floor magic circle
        int impactShakeX = 0;
        int impactShakeY = 0;
        if (phase == ForgeAnimation.Phase.ENHANCING && p >= 0.24F && p <= 0.40F) {
            float decay = 1.0F - (p - 0.24F) / 0.16F;
            impactShakeX = Math.round(Mth.sin(p * 180.0F) * 2.5F * decay);
            impactShakeY = Math.round(Mth.cos(p * 140.0F) * 2.0F * decay);
        } else if (phase == ForgeAnimation.Phase.BREAKTHROUGH && p >= 0.24F && p <= 0.54F) {
            float decay = 1.0F - Math.abs(p - 0.39F) / 0.15F;
            impactShakeX = Math.round(Mth.sin(p * 210.0F) * 3.0F * decay);
            impactShakeY = Math.round(Mth.cos(p * 170.0F) * 2.0F * decay);
        }
        int anvilTint = ARGB.color(Math.round(anvilFade * 255.0F), 0xFF, 0xFF, 0xFF);
        int ax = layout.anvilX() + impactShakeX;
        int ay = layout.anvilY() + impactShakeY;
        // Subtle grade/energy glow tint behind anvil silhouette on high grades or impact
        float anvilRimGlow = (grade.richness() * 0.28F)
                + (phase == ForgeAnimation.Phase.ENHANCING ? pulse(p, 0.24F, 0.40F, 0.72F) * 0.45F : 0.0F)
                + (phase == ForgeAnimation.Phase.BREAKTHROUGH ? pulse(p, 0.22F, 0.52F, 0.85F) * 0.55F : 0.0F);
        if (anvilRimGlow > 0.04F) {
            int rCol = grade.runeGlow();
            int glowArgb = ARGB.color(Math.round(anvilFade * Math.min(130.0F, anvilRimGlow * 175.0F)),
                    (rCol >> 16) & 0xFF, (rCol >> 8) & 0xFF, rCol & 0xFF);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, ANVIL, ax - 2, ay - 2,
                    layout.anvilW() + 4, layout.anvilH() + 4, glowArgb);
        }
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, ANVIL, ax, ay, layout.anvilW(), layout.anvilH(), anvilTint);

        // 2. Top Ornate Title Bar
        int titleOffY = Math.round(-uiSlide * (layout.titleH() + 12));
        drawTitleBar(graphics, font, layout, layout.titleY() + titleOffY, uiAlpha, grade);

        // 3. Left Status Panel (Grade Emblem + Weapon Name + +1..+10 Rune Gems)
        int leftOffX = Math.round(-uiSlide * (layout.leftW() + 18));
        drawLeftPanel(graphics, font, layout, view, anim, grade, layout.leftX() + leftOffX, layout.leftY(), uiAlpha, timeSec);

        // 4. Right Stats & Materials Panel
        int rightOffX = Math.round(uiSlide * (layout.rightW() + 18));
        drawRightPanel(graphics, font, layout, view, layout.rightX() + rightOffX, layout.rightY(), uiAlpha, mouseX, mouseY);

        // 5. Floating 3D Weapon Model (0092) above the anvil
        ItemStack shownWeapon = view.weapon();
        float yaw = timeSec * 22.0F + userYaw;
        float pitch = 10.0F + userPitch;
        float roll = -8.0F + Mth.sin(timeSec * 1.3F) * 2.5F;
        float zoom = 1.0F;
        float bobY = Mth.sin(timeSec * 2.2F) * 3.2F - (1.0F - weaponSettle) * 34.0F;

        if (phase == ForgeAnimation.Phase.ENHANCING) {
            shownWeapon = p < 0.30F ? anim.fromWeapon() : anim.toWeapon();
            float hitDip = pulse(p, 0.22F, 0.28F, 0.44F);
            float bounceUp = pulse(p, 0.42F, 0.62F, 0.92F);
            bobY += hitDip * 8.0F - bounceUp * 6.0F;
            zoom = 1.0F + bounceUp * 0.14F - hitDip * 0.06F;
            yaw += easeOutCubic(p) * 180.0F;
        } else if (phase == ForgeAnimation.Phase.BREAKTHROUGH) {
            shownWeapon = p < 0.50F ? anim.fromWeapon() : anim.toWeapon();
            float rise = pulse(p, 0.16F, 0.52F, 0.92F);
            bobY -= rise * 14.0F;
            zoom = 1.0F + rise * 0.22F;
            yaw += easeOutCubic(p) * 540.0F;
            roll = -8.0F * (1.0F - rise);
        }

        if (weaponSettle > 0.02F && !shownWeapon.isEmpty()) {
            int wx0 = layout.weaponX() + impactShakeX;
            int wy0 = layout.weaponY() + impactShakeY;
            graphics.guiRenderState.addPicturesInPictureState(new ForgeWeaponRenderer.State(
                    shownWeapon, yaw, pitch, roll, zoom, bobY,
                    wx0, wy0, wx0 + layout.weaponSize(), wy0 + layout.weaponSize()
            ));
            // Hover tooltip on the 3D weapon when idle
            if (!anim.isPlaying() && presence >= 0.95F
                    && mouseX >= wx0 && mouseX <= wx0 + layout.weaponSize()
                    && mouseY >= wy0 && mouseY <= wy0 + layout.weaponSize()) {
                graphics.setTooltipForNextFrame(font, shownWeapon, mouseX, mouseY);
            }
        }

        // 6. Foreground Additive VFX (embers, blade heat, light hammer strike, sparks, flash, breakthrough pillar)
        submitForegroundVfx(graphics, layout, anim, grade, timeSec, presence, bobY);

        // 7. Rising arcane rune glyphs (ambient on S-grade, strong during breakthrough) & crisp impact typography
        drawFloatingRunesAndCallouts(graphics, font, layout, view, anim, grade, timeSec, uiAlphaF);
    }

    private static void drawTitleBar(GuiGraphicsExtractor graphics, Font font, ForgeLayout layout, int y,
                                     int alpha, ForgeGrade grade) {
        if (alpha <= 4) return;
        int x = layout.titleX();
        int w = layout.titleW();
        int h = layout.titleH();
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, TITLE_BAR, x, y, w, h, ARGB.color(alpha, 0xFF, 0xFF, 0xFF));

        Component title = Component.translatable("screen.rpgmod.smithing.forge.title");
        float scale = layout.compact() ? 1.0F : 1.25F;
        int cx = x + w / 2;
        int cy = y + h / 2;
        int fill = ARGB.color(alpha, 0xFA, 0xE2, 0xA8);
        int glow = ARGB.color(Math.round(alpha * 0.36F), (grade.runeGlow() >> 16) & 0xFF, (grade.runeGlow() >> 8) & 0xFF, grade.runeGlow() & 0xFF);
        int outline = ARGB.color(Math.round(alpha * 0.88F), 0x10, 0x0A, 0x18);
        drawGlowingScaledText(graphics, font, title.getString(), cx, cy, scale, fill, glow, outline);
    }

    private static void drawLeftPanel(GuiGraphicsExtractor graphics, Font font, ForgeLayout layout, SmithingView view,
                                      ForgeAnimation anim, ForgeGrade grade, int x, int y, int alpha, float timeSec) {
        if (alpha <= 4) return;
        int w = layout.leftW();
        int h = layout.leftH();
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL, x, y, w, h, ARGB.color(alpha, 0xFF, 0xFF, 0xFF));

        boolean compact = layout.compact();
        int pad = compact ? 8 : Math.max(12, Math.round(w * 0.085F));
        int innerX = x + pad;
        int innerW = Math.max(24, w - 2 * pad);
        int cx = x + w / 2;
        int curY = y + (compact ? 7 : 12);

        // 1. Grade Crest Emblem (cracks & reassembles during breakthrough!)
        int embSize = compact ? Mth.clamp(Math.round(h * 0.27F), 28, 38)
                : Mth.clamp(Math.round(Math.min(innerW * 0.50F, h * 0.26F)), 46, 68);
        int embX = cx - embSize / 2;
        int embY = curY;

        ForgeAnimation.Phase phase = anim.phase();
        float p = anim.progress();
        float embShakeX = 0.0F;
        float embScale = 1.0F;
        int embTint = ARGB.color(alpha, 0xFF, 0xFF, 0xFF);
        float shatterGap = 0.0F;

        if (phase == ForgeAnimation.Phase.BREAKTHROUGH) {
            if (p >= 0.36F && p < 0.52F) {
                float crackT = (p - 0.36F) / 0.16F;
                embShakeX = Mth.sin(crackT * 42.0F) * 3.0F;
                shatterGap = crackT * (compact ? 3.0F : 5.5F);
            } else if (p >= 0.52F && p <= 0.78F) {
                float reformT = (p - 0.52F) / 0.26F;
                embScale = 1.0F + (1.0F - easeOutCubic(reformT)) * 0.22F;
            }
        }

        // Soft grade-colored bloom behind emblem
        int gc = grade.primary();
        int embGlow = ARGB.color(Math.round(alpha * (0.28F + 0.24F * grade.richness())),
                (gc >> 16) & 0xFF, (gc >> 8) & 0xFF, gc & 0xFF);
        int drawEmbW = Math.round(embSize * embScale);
        int drawEmbX = cx - drawEmbW / 2 + Math.round(embShakeX);
        int drawEmbY = embY + (embSize - drawEmbW) / 2;

        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, EMBLEM, drawEmbX - 2, drawEmbY - 2,
                drawEmbW + 4, drawEmbW + 4, embGlow);
        if (shatterGap > 0.4F) {
            // Brief dramatic split of the crest before reassembling as the new grade
            int split = Math.round(shatterGap);
            int crackGlow = ARGB.color(Math.round(alpha * 0.75F), 0xE8, 0xC8, 0xFF);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, EMBLEM, drawEmbX - split, drawEmbY, drawEmbW, drawEmbW, crackGlow);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, EMBLEM, drawEmbX + split, drawEmbY, drawEmbW, drawEmbW, embTint);
        } else {
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, EMBLEM, drawEmbX, drawEmbY, drawEmbW, drawEmbW, embTint);
        }

        // Crisp glowing Grade Letter centered inside the dark crystal plate
        float letterScale = compact ? 1.35F : (embSize >= 56 ? 2.15F : 1.75F);
        int letterFill = ARGB.color(alpha, (grade.highlight() >> 16) & 0xFF, (grade.highlight() >> 8) & 0xFF, grade.highlight() & 0xFF);
        int letterGlow = ARGB.color(Math.round(alpha * 0.55F), (gc >> 16) & 0xFF, (gc >> 8) & 0xFF, gc & 0xFF);
        int letterOut = ARGB.color(Math.round(alpha * 0.92F), 0x0B, 0x08, 0x12);
        drawGlowingScaledText(graphics, font, grade.letter(), cx + Math.round(embShakeX), embY + embSize / 2,
                letterScale, letterFill, letterGlow, letterOut);

        curY = embY + embSize + (compact ? 2 : 5);

        // 2. Weapon Name (cleanly fitted to panel inner width)
        ItemStack shownWeapon = phase == ForgeAnimation.Phase.BREAKTHROUGH && p < 0.50F ? anim.fromWeapon() : view.weapon();
        FormattedCharSequence name = RpgStyle.fit(font, shownWeapon.getHoverName(), innerW);
        graphics.text(font, name, cx - font.width(name) / 2, curY, withAlpha(TEXT_CREAM, alpha));
        curY += font.lineHeight + (compact ? 2 : 4);

        // 3. Stage Readout (+level / +max, or cracked status in coral red)
        WeaponState shownState = (phase == ForgeAnimation.Phase.ENHANCING && p < 0.48F)
                || (phase == ForgeAnimation.Phase.BREAKTHROUGH && p < 0.50F)
                ? anim.fromState() : view.state();
        Component stageLine;
        int stageColor;
        if (shownState.cracked()) {
            stageLine = Component.translatable("screen.rpgmod.smithing.cracked");
            stageColor = withAlpha(TEXT_LACKING, alpha);
        } else if (view.finished()) {
            stageLine = Component.translatable("screen.rpgmod.smithing.maximum", shownState.level());
            stageColor = withAlpha(TEXT_GOLD, alpha);
        } else {
            stageLine = Component.literal("+" + shownState.level() + " / +" + view.maxLevel());
            stageColor = withAlpha(ARGB.color(255, (grade.highlight() >> 16) & 0xFF,
                    (grade.highlight() >> 8) & 0xFF, grade.highlight() & 0xFF), alpha);
        }
        FormattedCharSequence fittedStage = RpgStyle.fit(font, stageLine, innerW);
        graphics.text(font, fittedStage, cx - font.width(fittedStage) / 2, curY, stageColor);
        curY += font.lineHeight + (compact ? 3 : 6);

        // Subtle forged divider
        graphics.fill(innerX + 4, curY, innerX + innerW - 4, curY + 1, ARGB.color(Math.round(alpha * 0.42F), 0xB8, 0x94, 0x52));
        curY += (compact ? 4 : 7);

        // 4. +1..+10 Rune Step Gems (2 rows x 5 columns)
        int maxSteps = Math.max(1, view.maxLevel());
        int cols = Math.min(5, maxSteps);
        int rows = (maxSteps + cols - 1) / cols;
        int gemGap = compact ? 2 : 4;
        int maxGemByWidth = (innerW - (cols - 1) * gemGap) / cols;
        int availGemH = Math.max(20, (y + h - (compact ? 18 : 28)) - curY);
        int maxGemByHeight = (availGemH - (rows - 1) * gemGap) / rows;
        int gemSize = Mth.clamp(Math.min(maxGemByWidth, maxGemByHeight), 10, compact ? 14 : 24);
        int gridW = cols * gemSize + (cols - 1) * gemGap;
        int gridX = cx - gridW / 2;

        int filledCount = shownState.level();
        int newlyLitIdx = (phase == ForgeAnimation.Phase.ENHANCING && p >= 0.46F) ? anim.toState().level() - 1 : -1;

        for (int i = 0; i < maxSteps; i++) {
            int gx = gridX + (i % cols) * (gemSize + gemGap);
            int gy = curY + (i / cols) * (gemSize + gemGap);
            boolean filled = i < filledCount;
            Identifier gemTex = filled ? GEM_FILLED : GEM_EMPTY;
            if (filled) {
                float gemPulse = 0.25F + 0.12F * Mth.sin(timeSec * 3.0F + i * 0.7F);
                if (i == newlyLitIdx) {
                    float flare = pulse(p, 0.46F, 0.62F, 0.95F);
                    gemPulse += flare * 0.85F;
                    int extra = Math.round(flare * (compact ? 2.5F : 4.5F));
                    int flashTint = ARGB.color(Math.round(alpha * Math.min(1.0F, flare * 0.95F)), 0xFF, 0xEC, 0xB8);
                    graphics.blitSprite(RenderPipelines.GUI_TEXTURED, GEM_FILLED,
                            gx - extra, gy - extra, gemSize + extra * 2, gemSize + extra * 2, flashTint);
                }
                int halo = ARGB.color(Math.round(alpha * Math.min(0.65F, gemPulse)),
                        (grade.runeGlow() >> 16) & 0xFF, (grade.runeGlow() >> 8) & 0xFF, grade.runeGlow() & 0xFF);
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, GEM_FILLED, gx - 1, gy - 1, gemSize + 2, gemSize + 2, halo);
            }
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, gemTex, gx, gy, gemSize, gemSize, ARGB.color(alpha, 0xFF, 0xFF, 0xFF));
        }

        // 5. Bottom footer caption (grade label or next breakthrough weapon name)
        int footY = y + h - pad - font.lineHeight + 1;
        Component foot = view.next().isPresent()
                ? Component.translatable("screen.rpgmod.smithing.forge.next_tier", view.next().get().getHoverName())
                : Component.translatable("screen.rpgmod.smithing.grade", grade.letter());
        FormattedCharSequence fittedFoot = RpgStyle.fit(font, foot, innerW);
        int footCol = view.next().isPresent() ? withAlpha(TEXT_GOLD, alpha) : withAlpha(TEXT_MUTED, alpha);
        graphics.text(font, fittedFoot, cx - font.width(fittedFoot) / 2, footY, footCol);
    }

    private static void drawRightPanel(GuiGraphicsExtractor graphics, Font font, ForgeLayout layout, SmithingView view,
                                       int x, int y, int alpha, int mouseX, int mouseY) {
        if (alpha <= 4) return;
        int w = layout.rightW();
        int h = layout.rightH();
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL, x, y, w, h, ARGB.color(alpha, 0xFF, 0xFF, 0xFF));

        boolean compact = layout.compact();
        int pad = compact ? 8 : Math.max(12, Math.round(w * 0.085F));
        int innerX = x + pad;
        int innerW = Math.max(24, w - 2 * pad);
        int curY = y + (compact ? 8 : 13);

        // 1. Stats Section
        Component statsHead = Component.translatable("screen.rpgmod.smithing.forge.stats");
        FormattedCharSequence fittedHead = RpgStyle.fit(font, statsHead, innerW);
        graphics.text(font, fittedHead, innerX, curY, withAlpha(TEXT_GOLD, alpha));
        curY += font.lineHeight + (compact ? 2 : 4);

        if (view.finished()) {
            Component atk = Component.translatable("screen.rpgmod.smithing.attack", RpgStyle.number(view.attack()));
            graphics.text(font, RpgStyle.fit(font, atk, innerW), innerX, curY, withAlpha(TEXT_GOLD, alpha));
            curY += font.lineHeight + (compact ? 3 : 6);
        } else {
            double delta = view.nextAttack() - view.attack();
            String deltaStr = delta > 0.01 ? " (+" + RpgStyle.number(delta) + ")" : "";
            Component atkLine = compact
                    ? Component.literal(RpgStyle.number(view.attack()) + "→" + RpgStyle.number(view.nextAttack()))
                    : Component.translatable("screen.rpgmod.smithing.attack_change",
                            RpgStyle.number(view.attack()), RpgStyle.number(view.nextAttack()) + deltaStr);
            graphics.text(font, RpgStyle.fit(font, atkLine, innerW), innerX, curY, withAlpha(TEXT_CREAM, alpha));
            curY += font.lineHeight + (compact ? 2 : 4);

            // Sleek attack progression bar on non-compact screens
            if (!compact) {
                int barH = 4;
                graphics.fill(innerX, curY, innerX + innerW, curY + barH, ARGB.color(Math.round(alpha * 0.65F), 0x16, 0x12, 0x22));
                double denom = Math.max(1.0, view.nextAttack());
                int curFill = Math.round((float) (innerW * Mth.clamp(view.attack() / denom, 0.15, 0.92)));
                graphics.fill(innerX, curY, innerX + innerW, curY + barH, ARGB.color(Math.round(alpha * 0.72F), 0x62, 0xC8, 0x92));
                graphics.fill(innerX, curY, innerX + curFill, curY + barH, ARGB.color(Math.round(alpha * 0.92F), 0xA8, 0x72, 0xF0));
                curY += barH + 5;
            }
        }

        if (view.opens().isPresent()) {
            Component opens = Component.translatable("screen.rpgmod.smithing.opens", view.opens().get());
            graphics.text(font, RpgStyle.fit(font, opens, innerW), innerX, curY, withAlpha(TEXT_ENOUGH, alpha));
            curY += font.lineHeight + (compact ? 2 : 4);
        }

        // Divider before required materials
        graphics.fill(innerX, curY, innerX + innerW, curY + 1, ARGB.color(Math.round(alpha * 0.42F), 0xB8, 0x94, 0x52));
        curY += (compact ? 4 : 6);

        // 2. Required Materials & Gold
        if (!compact) {
            Component costHead = Component.translatable("screen.rpgmod.smithing.forge.materials");
            graphics.text(font, RpgStyle.fit(font, costHead, innerW), innerX, curY, withAlpha(TEXT_GOLD, alpha));
            curY += font.lineHeight + 4;
        }

        int noteAreaH = font.lineHeight + (compact ? 5 : 8);
        int maxCostBottom = y + h - pad - noteAreaH;
        int count = view.costs().size();
        int rowGap = compact ? 2 : 4;
        int rowH = compact ? 18 : Math.min(28, Math.max(22, (maxCostBottom - curY - Math.max(0, count - 1) * rowGap) / Math.max(1, count)));

        for (int i = 0; i < count; i++) {
            SmithingView.Cost cost = view.costs().get(i);
            int ry = curY + i * (rowH + rowGap);
            if (ry + rowH > maxCostBottom + 2) break;

            int cardBg = ARGB.color(Math.round(alpha * 0.56F), 0x10, 0x0C, 0x1A);
            int border = cost.paid()
                    ? ARGB.color(Math.round(alpha * 0.48F), 0x8C, 0x72, 0x46)
                    : ARGB.color(Math.round(alpha * 0.72F), 0xC8, 0x44, 0x4A);
            graphics.fill(innerX, ry, innerX + innerW, ry + rowH, cardBg);
            graphics.fill(innerX, ry, innerX + innerW, ry + 1, border);
            graphics.fill(innerX, ry + rowH - 1, innerX + innerW, ry + rowH, border);
            graphics.fill(innerX, ry, innerX + 1, ry + rowH, border);
            graphics.fill(innerX + innerW - 1, ry, innerX + innerW, ry + rowH, border);

            int iconX = innerX + (compact ? 2 : 4);
            int iconY = ry + (rowH - 16) / 2;
            RpgStyle.good(graphics, cost.good(), iconX, iconY);

            int textX = iconX + 18 + (compact ? 0 : 2);
            int textRoom = Math.max(14, innerX + innerW - textX - 3);
            int amtColor = cost.paid() ? withAlpha(TEXT_ENOUGH, alpha) : withAlpha(TEXT_LACKING, alpha);
            Component ratio = Component.literal("%,d / %,d".formatted(cost.good().count(), cost.need()));

            if (compact) {
                Component shortRatio = Component.literal("%,d/%,d".formatted(cost.good().count(), cost.need()));
                graphics.text(font, RpgStyle.fit(font, shortRatio, textRoom), textX, ry + (rowH - font.lineHeight) / 2 + 1, amtColor);
                if (mouseX >= innerX && mouseX <= innerX + innerW && mouseY >= ry && mouseY <= ry + rowH) {
                    graphics.setTooltipForNextFrame(font, Component.empty().append(cost.good().name()).append(" ").append(ratio), mouseX, mouseY);
                }
            } else {
                graphics.text(font, RpgStyle.fit(font, cost.good().name(), textRoom), textX, ry + 3, withAlpha(TEXT_MUTED, alpha));
                graphics.text(font, RpgStyle.fit(font, ratio, textRoom), textX, ry + rowH - font.lineHeight - 2, amtColor);
            }
        }

        // 3. Bottom Note / Status Line
        int noteY = y + h - pad - font.lineHeight + 1;
        int noteColor = (view.ready() || view.finished()) ? withAlpha(TEXT_MUTED, alpha) : withAlpha(TEXT_LACKING, alpha);
        FormattedCharSequence fittedNote = RpgStyle.fit(font, view.note(), innerW);
        graphics.text(font, fittedNote, innerX + (innerW - font.width(fittedNote)) / 2, noteY, noteColor);
    }

    private static void submitForegroundVfx(GuiGraphicsExtractor graphics, ForgeLayout layout, ForgeAnimation anim,
                                            ForgeGrade grade, float timeSec, float presence, float weaponBobY) {
        float vfxCx = layout.vfxX() + layout.vfxW() * 0.5F;
        float vfxCy = layout.vfxY() + layout.vfxH() * 0.5F;
        float wRelX = layout.weaponCenterX() - vfxCx;
        float wRelY = layout.weaponCenterY() + weaponBobY - vfxCy;
        float wRadius = layout.weaponSize() * 0.52F;

        ForgeAnimation.Phase phase = anim.phase();
        float p = anim.progress();

        float heat = 0.0F;
        float hammerA = 0.0F, hammerX = wRelX, hammerY = wRelY, hammerSize = layout.weaponSize() * 0.92F, hammerRot = 0.0F;
        float sparksA = 0.0F, sparksR = wRadius * 0.6F, sparksRot = 0.0F;
        int sparksCol = 0xFFBA56;
        float flashA = 0.0F, flashR = wRadius * 0.6F;
        int flashCol = 0xFFE8B0;
        float pillarA = 0.0F, pillarW = layout.anvilW() * 0.95F, pillarH = layout.vfxH() * 0.96F;
        int pillarCol = ARCANE_VIOLET;

        if (phase == ForgeAnimation.Phase.ENHANCING) {
            // 0.00..0.34: Radiant light hammer swings down onto weapon
            if (p <= 0.36F) {
                float swing = easeInCubic(Mth.clamp(p / 0.25F, 0.0F, 1.0F));
                float fadeOut = p < 0.25F ? Mth.clamp(p / 0.08F, 0.0F, 1.0F) : 1.0F - (p - 0.25F) / 0.11F;
                hammerA = Mth.clamp(fadeOut, 0.0F, 1.0F) * 0.95F;
                hammerX = wRelX + Mth.lerp(swing, wRadius * 0.72F, wRadius * 0.06F);
                hammerY = wRelY + Mth.lerp(swing, -wRadius * 0.92F, -wRadius * 0.08F);
                hammerRot = Mth.lerp(swing, 26.0F, -28.0F);
            }
            // 0.23..0.76: Anvil sparks burst radially + localized impact flare
            if (p >= 0.23F && p <= 0.78F) {
                float spT = (p - 0.23F) / 0.55F;
                sparksA = (1.0F - spT * spT) * 1.15F;
                sparksR = wRadius * (0.45F + easeOutCubic(spT) * 1.35F);
                sparksRot = spT * 28.0F;
                sparksCol = blendRgb(0xFFAE42, grade.runeGlow(), 0.25F + 0.35F * spT);
            }
            if (p >= 0.23F && p <= 0.62F) {
                float flT = (p - 0.23F) / 0.39F;
                flashA = pulse(flT, 0.0F, 0.18F, 1.0F) * 0.98F;
                flashR = wRadius * (0.55F + easeOutCubic(flT) * 0.85F);
                flashCol = blendRgb(0xFFF2CC, ARCANE_VIOLET, flT * 0.55F);
            }
            // 0.24..0.84: Blade incandescent heat glow from center
            heat = pulse(p, 0.24F, 0.42F, 0.88F);
        } else if (phase == ForgeAnimation.Phase.BREAKTHROUGH) {
            ForgeGrade toGrade = ForgeGrade.ofTier(anim.toState().tier());
            float shift = easeOutCubic(Mth.clamp((p - 0.44F) / 0.22F, 0.0F, 1.0F));
            pillarCol = blendRgb(ARCANE_VIOLET, toGrade.primary(), shift);
            // 0.20..0.88: Ascending light pillar piercing anvil & weapon
            pillarA = pulse(p, 0.18F, 0.48F, 0.90F) * 1.12F;
            pillarW = layout.anvilW() * (0.72F + 0.52F * pulse(p, 0.25F, 0.50F, 0.88F));
            // Sparks & localized flare at ascension peak
            if (p >= 0.38F && p <= 0.88F) {
                float spT = (p - 0.38F) / 0.50F;
                sparksA = (1.0F - spT * spT) * 1.10F;
                sparksR = wRadius * (0.55F + easeOutCubic(spT) * 1.55F);
                sparksRot = -spT * 42.0F;
                sparksCol = blendRgb(ARCANE_VIOLET, toGrade.highlight(), 0.60F);
            }
            if (p >= 0.42F && p <= 0.78F) {
                float flT = (p - 0.42F) / 0.36F;
                flashA = pulse(flT, 0.0F, 0.22F, 1.0F) * 1.05F;
                flashR = wRadius * (0.72F + easeOutCubic(flT) * 0.95F);
                flashCol = toGrade.highlight();
            }
            heat = pulse(p, 0.28F, 0.52F, 0.85F) * 0.85F;
        }

        graphics.guiRenderState.addPicturesInPictureState(new ForgeVfxRenderer.State(
                timeSec,
                wRelX, wRelY, wRadius,
                grade.primary(), grade.runeGlow(), grade.richness(),
                presence,
                heat,
                hammerA, hammerX, hammerY, hammerSize, hammerRot,
                sparksA, sparksR, sparksRot, sparksCol,
                flashA, flashR, flashCol,
                pillarA, pillarW, pillarH, pillarCol,
                layout.vfxX(), layout.vfxY(),
                layout.vfxX() + layout.vfxW(), layout.vfxY() + layout.vfxH()
        ));
    }

    private static void drawFloatingRunesAndCallouts(GuiGraphicsExtractor graphics, Font font, ForgeLayout layout,
                                                     SmithingView view, ForgeAnimation anim, ForgeGrade grade,
                                                     float timeSec, float uiAlphaF) {
        ForgeAnimation.Phase phase = anim.phase();
        float p = anim.progress();
        int cx = layout.stageCenterX();

        // 1. Floating rune glyphs: gently orbiting on A/S grades, surging upward during breakthrough!
        boolean showRunes = grade.index() >= 4 || phase == ForgeAnimation.Phase.BREAKTHROUGH;
        if (showRunes && uiAlphaF > 0.2F) {
            int count = phase == ForgeAnimation.Phase.BREAKTHROUGH ? 10 : (grade == ForgeGrade.S ? 7 : 4);
            float runeIntensity = phase == ForgeAnimation.Phase.BREAKTHROUGH
                    ? pulse(p, 0.18F, 0.50F, 0.92F)
                    : (grade == ForgeGrade.S ? 0.72F : 0.40F) * uiAlphaF;
            if (runeIntensity > 0.05F) {
                for (int i = 0; i < count; i++) {
                    float cycle = (timeSec * (phase == ForgeAnimation.Phase.BREAKTHROUGH ? 0.65F : 0.24F) + i * 0.19F) % 1.0F;
                    float angle = i * (Mth.TWO_PI / count) + timeSec * 0.55F;
                    float spreadX = Mth.cos(angle) * (layout.stageW() * 0.34F);
                    int rx = cx + Math.round(spreadX);
                    int ry = layout.anvilY() + layout.anvilH() / 2 - Math.round(cycle * layout.stageH() * 0.85F);
                    float a = Mth.sin(cycle * Mth.PI) * runeIntensity;
                    if (a > 0.06F) {
                        int rc = blendRgb(grade.runeGlow(), 0xFFF4DC, 0.35F);
                        int fill = ARGB.color(Math.round(a * 235.0F), (rc >> 16) & 0xFF, (rc >> 8) & 0xFF, rc & 0xFF);
                        int glow = ARGB.color(Math.round(a * 90.0F), (grade.primary() >> 16) & 0xFF, (grade.primary() >> 8) & 0xFF, grade.primary() & 0xFF);
                        int out = ARGB.color(Math.round(a * 160.0F), 0x0C, 0x08, 0x16);
                        drawGlowingScaledText(graphics, font, RUNE_GLYPHS[i % RUNE_GLYPHS.length],
                                rx, ry, layout.compact() ? 0.95F : 1.2F, fill, glow, out);
                    }
                }
            }
        }

        // 2. Enhance Success: large "+n" drops cleanly above the weapon!
        if (phase == ForgeAnimation.Phase.ENHANCING && p >= 0.50F) {
            float dropT = Mth.clamp((p - 0.50F) / 0.16F, 0.0F, 1.0F);
            float fade = p > 0.88F ? (1.0F - (p - 0.88F) / 0.12F) : 1.0F;
            float scale = (layout.compact() ? 1.85F : 2.85F) * (1.35F - 0.35F * easeOutBack(dropT));
            int dropY = layout.weaponY() + Math.round(Mth.lerp(easeOutCubic(dropT), -18.0F, layout.compact() ? 6.0F : 12.0F));
            String num = "+" + anim.toState().level();
            int a = Math.round(Mth.clamp(fade, 0.0F, 1.0F) * 255.0F);
            int fill = ARGB.color(a, 0xFF, 0xF3, 0xC4);
            int glow = ARGB.color(Math.round(a * 0.55F), 0xC8, 0x7A, 0xFF);
            int out = ARGB.color(Math.round(a * 0.92F), 0x12, 0x0A, 0x1E);
            drawGlowingScaledText(graphics, font, num, cx, dropY, scale, fill, glow, out);
        }

        // 3. Breakthrough Ascension: bold "E → D" grade transformation banner!
        if (phase == ForgeAnimation.Phase.BREAKTHROUGH && p >= 0.52F) {
            float popT = Mth.clamp((p - 0.52F) / 0.16F, 0.0F, 1.0F);
            float fade = p > 0.90F ? (1.0F - (p - 0.90F) / 0.10F) : 1.0F;
            ForgeGrade fromG = ForgeGrade.ofTier(anim.fromState().tier());
            ForgeGrade toG = ForgeGrade.ofTier(anim.toState().tier());
            float scale = (layout.compact() ? 1.55F : 2.35F) * (1.30F - 0.30F * easeOutBack(popT));
            int textY = layout.weaponY() + Math.round(Mth.lerp(easeOutCubic(popT), -16.0F, layout.compact() ? 4.0F : 10.0F));
            String banner = fromG.letter() + " → " + toG.letter();
            int a = Math.round(Mth.clamp(fade, 0.0F, 1.0F) * 255.0F);
            int hc = toG.highlight();
            int pc = toG.primary();
            int fill = ARGB.color(a, (hc >> 16) & 0xFF, (hc >> 8) & 0xFF, hc & 0xFF);
            int glow = ARGB.color(Math.round(a * 0.62F), (pc >> 16) & 0xFF, (pc >> 8) & 0xFF, pc & 0xFF);
            int out = ARGB.color(Math.round(a * 0.95F), 0x10, 0x08, 0x18);
            drawGlowingScaledText(graphics, font, banner, cx, textY, scale, fill, glow, out);
        }

        // 4. Subtle drag-to-rotate hint below weapon on roomy screens while idle
        if (!layout.compact() && !anim.isPlaying() && uiAlphaF > 0.9F && layout.stageH() >= 180) {
            Component hint = Component.translatable("screen.rpgmod.smithing.forge.drag_hint");
            FormattedCharSequence fitted = RpgStyle.fit(font, hint, layout.stageW());
            int hy = layout.buttonY() - font.lineHeight - 4;
            graphics.text(font, fitted, cx - font.width(fitted) / 2, hy,
                    ARGB.color(Math.round(uiAlphaF * 135.0F), 0xC8, 0xBE, 0xD8));
        }
    }

    /** Draws crisp scaled text with a soft outer glow halo and dark 1px outline for readability at any GUI scale. */
    public static void drawGlowingScaledText(GuiGraphicsExtractor graphics, Font font, String text,
                                             int centerX, int centerY, float scale,
                                             int fillArgb, int glowArgb, int outlineArgb) {
        if (text.isEmpty() || ARGB.alpha(fillArgb) <= 2) return;
        int w = font.width(text);
        int h = font.lineHeight;
        graphics.pose().pushMatrix();
        graphics.pose().translate((float) centerX, (float) centerY);
        graphics.pose().scale(scale, scale);
        int ox = -w / 2;
        int oy = -h / 2;
        // Soft wide glow pass
        if (ARGB.alpha(glowArgb) > 4) {
            graphics.text(font, text, ox - 2, oy, glowArgb, false);
            graphics.text(font, text, ox + 2, oy, glowArgb, false);
            graphics.text(font, text, ox, oy - 2, glowArgb, false);
            graphics.text(font, text, ox, oy + 2, glowArgb, false);
        }
        // Crisp 4-way dark outline
        graphics.text(font, text, ox - 1, oy, outlineArgb, false);
        graphics.text(font, text, ox + 1, oy, outlineArgb, false);
        graphics.text(font, text, ox, oy - 1, outlineArgb, false);
        graphics.text(font, text, ox, oy + 1, outlineArgb, false);
        // Foreground core
        graphics.text(font, text, ox, oy, fillArgb, false);
        graphics.pose().popMatrix();
    }

    private static ForgeGrade displayGrade(SmithingView view, ForgeAnimation anim) {
        if (anim.phase() == ForgeAnimation.Phase.BREAKTHROUGH && anim.progress() < 0.50F) {
            return ForgeGrade.ofTier(anim.fromState().tier());
        }
        return ForgeGrade.ofTier(view.state().tier());
    }

    private static int withAlpha(int argb, int alpha) {
        return ARGB.color(alpha, ARGB.red(argb), ARGB.green(argb), ARGB.blue(argb));
    }

    private static int blendRgb(int a, int b, float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        int r = Math.round(Mth.lerp(t, (a >> 16) & 0xFF, (b >> 16) & 0xFF));
        int g = Math.round(Mth.lerp(t, (a >> 8) & 0xFF, (b >> 8) & 0xFF));
        int bl = Math.round(Mth.lerp(t, a & 0xFF, b & 0xFF));
        return (r << 16) | (g << 8) | bl;
    }

    private static float pulse(float t, float start, float peak, float end) {
        if (t <= start || t >= end) return 0.0F;
        if (t < peak) return easeOutCubic((t - start) / Math.max(0.001F, peak - start));
        return 1.0F - easeInCubic((t - peak) / Math.max(0.001F, end - peak));
    }

    private static float easeOutCubic(float t) {
        t = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - t * t * t;
    }

    private static float easeInCubic(float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        return t * t * t;
    }

    private static float easeOutBack(float t) {
        t = Mth.clamp(t, 0.0F, 1.0F) - 1.0F;
        float s = 1.55F;
        return 1.0F + t * t * ((s + 1.0F) * t + s);
    }
}
