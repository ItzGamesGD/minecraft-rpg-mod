package dev.itzgamesgd.rpgmod.client.gear.smithing;

import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Proposal A — Forge Anvil (대장간 모루):
 * The 3D weapon rests over an iron anvil; each hammer blow showers hot sparks and molten glow,
 * and higher enhancement steps heat the blade toward white-gold/grade incandescence.
 */
final class ForgeAnvilLook implements SmithingLook {
    static final ForgeAnvilLook INSTANCE = new ForgeAnvilLook();

    private ForgeAnvilLook() {
    }

    @Override
    public SmithingProposal proposal() {
        return SmithingProposal.A;
    }

    @Override
    public void drawBackdrop(GuiGraphicsExtractor g, SmithingContext ctx) {
        // Warm darkened forge vignette behind the panel.
        g.fillGradient(0, 0, g.guiWidth(), g.guiHeight(), 0x55120A07, 0x80210D06);
    }

    @Override
    public void drawStage(GuiGraphicsExtractor g, SmithingContext ctx) {
        int sx = ctx.stageX(), sy = ctx.stageY(), sw = ctx.stageW(), sh = ctx.stageH();
        int cx = sx + sw / 2;
        int anvilY = sy + sh - 56;
        SmithingGrade grade = ctx.displayGrade();
        float richness = grade.richness();
        float heat = ctx.levelRatio();
        boolean hover = ctx.buttonHovered() && ctx.view().ready() && !ctx.anim().isPlaying();

        // Dark charcoal stone chamber with warm hearth glow rising from the bottom.
        int topBg = SmithingDraw.lerpRgb(0x161214, grade.deep(), 0.25F + richness * 0.22F);
        int botBg = SmithingDraw.lerpRgb(0x2D160C, 0x54220D, heat * 0.65F + (hover ? 0.25F : 0.0F));
        g.fillGradient(sx, sy, sx + sw, sy + sh, SmithingDraw.argb(topBg, 0.96F), SmithingDraw.argb(botBg, 0.96F));

        // Grade-scaled trim border (simple iron for E, gilded crimson-gold for S).
        int borderRgb = SmithingDraw.lerpRgb(0x705644, grade.primary(), 0.35F + richness * 0.65F);
        g.outline(sx, sy, sw, sh, SmithingDraw.argb(borderRgb, 0.9F));
        if (richness >= 0.6F) {
            g.outline(sx + 2, sy + 2, sw - 4, sh - 4, SmithingDraw.argb(grade.highlight(), 0.45F * richness));
        }

        // Hearth coal glow at the bottom of the forge stage.
        float coalPulse = 0.72F + 0.14F * Mth.sin(ctx.timeSec() * 2.2F);
        int coalRgb = SmithingDraw.lerpRgb(0xFF6B1E, grade.primary(), richness * 0.45F);
        SmithingDraw.halo(g, cx, anvilY + 26, 56 + Math.round(richness * 14), coalRgb,
                (0.28F + heat * 0.30F + (hover ? 0.18F : 0.0F)) * coalPulse);

        // Compute hammer strike impact kinematics for enhance (2 blows) and breakthrough (3 blows).
        float hammerAngle = -0.52F;
        float hammerX = cx + 48;
        float hammerY = sy + 28;
        float impactShakeY = 0.0F;
        float sparkBurst = 0.0F;
        float burstOriginT = 0.0F;

        if (ctx.isEnhancing()) {
            float t = ctx.anim().progress();
            // Two rhythmic strikes peaking at t = 0.26 and t = 0.58.
            float s1 = strikeWave(t, 0.12F, 0.26F, 0.40F);
            float s2 = strikeWave(t, 0.42F, 0.58F, 0.78F);
            float swing = Math.max(s1, s2);
            hammerAngle = Mth.lerp(swing, -0.78F, 0.48F);
            hammerX = cx + 38 - swing * 16;
            hammerY = sy + 24 + swing * 18;
            if (t >= 0.26F && t < 0.46F) {
                burstOriginT = (t - 0.26F) / 0.20F;
                sparkBurst = 1.0F;
                impactShakeY = (1.0F - burstOriginT) * 3.0F;
            } else if (t >= 0.58F) {
                burstOriginT = Math.min(1.0F, (t - 0.58F) / 0.38F);
                sparkBurst = 1.25F;
                impactShakeY = Math.max(0.0F, 1.0F - burstOriginT * 2.0F) * 4.0F;
            }
        } else if (ctx.isBreakingThrough()) {
            float t = ctx.anim().progress();
            float s1 = strikeWave(t, 0.06F, 0.18F, 0.28F);
            float s2 = strikeWave(t, 0.28F, 0.40F, 0.50F);
            float s3 = strikeWave(t, 0.50F, 0.62F, 0.80F);
            float swing = Math.max(s1, Math.max(s2, s3));
            hammerAngle = Mth.lerp(swing, -0.92F, 0.54F);
            hammerX = cx + 40 - swing * 20;
            hammerY = sy + 22 + swing * 20;
            if (t >= 0.60F) {
                burstOriginT = (t - 0.60F) / 0.40F;
                sparkBurst = 1.6F;
                impactShakeY = Math.max(0.0F, 1.0F - burstOriginT * 2.2F) * 5.0F;
            } else if (t >= 0.18F) {
                burstOriginT = ((t - 0.18F) % 0.22F) / 0.22F;
                sparkBurst = 0.9F;
                impactShakeY = Math.max(0.0F, 1.0F - burstOriginT * 3.0F) * 2.5F;
            }
        } else if (hover) {
            hammerAngle = -0.72F + 0.08F * Mth.sin(ctx.timeSec() * 3.8F);
            hammerY = sy + 23;
        }

        int yOff = Math.round(impactShakeY);

        // Anvil silhouette beneath the blade.
        SmithingDraw.sprite(g, SmithingDraw.ANVIL, cx - 32, anvilY + yOff, 64, 40, 0xFFFFFFFF);

        // Incandescent blade heat aura that grows stronger from +0 to +10.
        int bladeRgb = SmithingDraw.lerpRgb(0xFF7D24, grade.highlight(), 0.25F + heat * 0.5F);
        float bladeGlow = 0.18F + heat * 0.42F + (hover ? 0.16F : 0.0F) + (sparkBurst > 0 ? 0.28F * (1.0F - burstOriginT) : 0.0F);
        SmithingDraw.halo(g, cx, sy + 44 + yOff, 26 + Math.round(heat * 18 + richness * 10), bladeRgb, bladeGlow);

        // 3D Weapon model lying across the anvil, gently turning to show 3D depth.
        float yaw = ctx.isBreakingThrough()
                ? ctx.anim().progress() * 360.0F
                : 18.0F * Mth.sin(ctx.timeSec() * (hover ? 1.8F : 0.9F));
        float roll = ctx.isBreakingThrough() && ctx.anim().progress() > 0.56F ? 0.0F : 42.0F;
        float zoom = ctx.isBreakingThrough() ? (1.0F + 0.18F * Mth.sin(ctx.anim().progress() * Mth.PI)) : 1.05F;
        SmithingDraw.weapon3D(g, ctx.displayWeapon(), cx, sy + 44 + yOff, 76, yaw, 8.0F, roll, zoom);

        // Forging hammer poised/striking (hidden once max level reached).
        if (!ctx.isMaxed() || ctx.anim().isPlaying()) {
            float hammerAlpha = ctx.view().ready() || ctx.anim().isPlaying() ? 0.96F : 0.42F;
            SmithingDraw.rotatedSprite(g, SmithingDraw.HAMMER, hammerX, hammerY, 30.0F, hammerAngle, SmithingDraw.argb(0xFFFFFF, hammerAlpha));
        }

        // Ambient rising forge embers (10–18 sparks depending on grade richness & heat).
        int emberCount = 8 + Math.round((heat + richness) * 5);
        for (int i = 0; i < emberCount; i++) {
            float seed = i * 1.618F;
            float cycle = (ctx.timeSec() * (0.35F + (i % 3) * 0.12F) + seed) % 1.0F;
            int ex = sx + 16 + Math.round(((seed * 53.0F) % 1.0F) * (sw - 32) + Mth.sin(cycle * 5.0F + seed) * 6.0F);
            int ey = sy + sh - 24 - Math.round(cycle * (sh - 34));
            float ea = Mth.sin(cycle * Mth.PI) * (0.45F + heat * 0.4F);
            int ec = i % 3 == 0 ? grade.highlight() : 0xFF9C38;
            SmithingDraw.sprite(g, SmithingDraw.SPARK, ex, ey, 5, 5, SmithingDraw.argb(ec, ea));
        }

        // Impact spark shower + localized ring bloom on hammer strike.
        if (sparkBurst > 0.0F && burstOriginT < 1.0F) {
            float fade = 1.0F - burstOriginT * burstOriginT;
            int count = Math.round(14 * sparkBurst);
            for (int i = 0; i < count; i++) {
                float angle = -Mth.PI * (0.08F + 0.84F * (i / (float) Math.max(1, count - 1)));
                float dist = (10.0F + (i % 4) * 9.0F) * SmithingDraw.easeOutCubic(burstOriginT) * sparkBurst;
                int px = cx + Math.round(Mth.cos(angle) * dist);
                int py = sy + 52 + Math.round(Mth.sin(angle) * dist + burstOriginT * burstOriginT * 18.0F);
                int col = (i % 2 == 0) ? 0xFFE68A : (ctx.isBreakingThrough() ? grade.primary() : 0xFF7A24);
                SmithingDraw.sprite(g, SmithingDraw.SPARK, px - 3, py - 3, 6, 6, SmithingDraw.argb(col, fade));
            }
            if (ctx.isBreakingThrough() && ctx.anim().progress() >= 0.56F) {
                int size = Math.round(42 + burstOriginT * 52);
                SmithingDraw.burst(g, cx, sy + 46, size, grade.primary(), fade * 0.85F);
            }
        }

        // Top-left grade badge and top-right +level forge stamp.
        SmithingDraw.gradeBadge(g, ctx.font(), grade, sx + 6, sy + 6);
        Component stepTag = ctx.view().state().cracked()
                ? Component.translatable("screen.rpgmod.smithing.cracked")
                : Component.literal("+" + ctx.displayLevel() + " / +" + ctx.view().maxLevel());
        int tagW = ctx.font().width(stepTag) + 10;
        g.fill(sx + sw - tagW - 6, sy + 6, sx + sw - 6, sy + 19, SmithingDraw.argb(0x1C1412, 0.85F));
        g.outline(sx + sw - tagW - 6, sy + 6, tagW, 13, SmithingDraw.argb(coalRgb, 0.8F));
        g.text(ctx.font(), stepTag, sx + sw - tagW - 1, sy + 9, ctx.view().state().cracked() ? RpgStyle.LACKING : RpgStyle.ACCENT);

        SmithingDraw.drawStageCaption(g, ctx, 0x160F0D, borderRgb);
    }

    private static float strikeWave(float t, float start, float peak, float end) {
        if (t < start || t > end) return 0.0F;
        if (t <= peak) return SmithingDraw.easeInOutQuad((t - start) / (peak - start));
        return 1.0F - SmithingDraw.easeOutCubic((t - peak) / (end - peak));
    }

    @Override
    public void drawProgress(GuiGraphicsExtractor g, SmithingContext ctx, int x, int y, int width) {
        int max = Math.max(1, ctx.view().maxLevel());
        int level = ctx.displayLevel();
        int gap = 3;
        int ingotW = Math.max(10, (width - gap * (max - 1)) / max);
        int totalW = ingotW * max + gap * (max - 1);
        int startX = x + (width - totalW) / 2;
        SmithingGrade grade = ctx.displayGrade();

        for (int i = 0; i < max; i++) {
            int ix = startX + i * (ingotW + gap);
            boolean lit = i < level;
            boolean next = i == level && ctx.buttonHovered() && ctx.view().ready() && !ctx.isBreakthroughReady();
            int fill = lit
                    ? SmithingDraw.lerpRgb(0xD9651C, grade.highlight(), i / (float) Math.max(1, max - 1))
                    : (next ? 0x5A361C : 0x1E1818);
            int rim = lit ? grade.primary() : (next ? 0xFFB04A : 0x4A3A36);
            g.fill(ix, y + 3, ix + ingotW, y + 13, SmithingDraw.argb(fill, 0.95F));
            g.outline(ix, y + 3, ingotW, 10, SmithingDraw.argb(rim, 0.9F));
            if (lit) {
                g.fill(ix + 1, y + 4, ix + ingotW - 1, y + 6, SmithingDraw.argb(0xFFF2C2, 0.55F));
            }
        }
    }

    @Override
    public void drawCostCard(GuiGraphicsExtractor g, SmithingContext ctx, int x, int y, int width, int height, SmithingView.Cost cost) {
        SmithingDraw.themedCostCard(g, ctx, x, y, width, height, cost, 0x1D1514, 0x8F5E38);
    }

    @Override
    public void tickSoundCues(SmithingContext ctx) {
        if (ctx.isEnhancing()) {
            if (ctx.anim().consumeCue(0, 0.25F)) SmithingDraw.uiSound(SoundEvents.ANVIL_USE, 1.15F, 0.55F);
            if (ctx.anim().consumeCue(1, 0.57F)) {
                SmithingDraw.uiSound(SoundEvents.ANVIL_USE, 1.32F, 0.65F);
                SmithingDraw.uiSound(RpgSounds.SPARK.event(), 1.1F, 0.45F);
            }
        } else if (ctx.isBreakingThrough()) {
            if (ctx.anim().consumeCue(0, 0.17F)) SmithingDraw.uiSound(SoundEvents.ANVIL_USE, 0.85F, 0.5F);
            if (ctx.anim().consumeCue(1, 0.39F)) SmithingDraw.uiSound(SoundEvents.ANVIL_USE, 1.0F, 0.55F);
            if (ctx.anim().consumeCue(2, 0.60F)) {
                SmithingDraw.uiSound(SoundEvents.ANVIL_USE, 0.72F, 0.7F);
                SmithingDraw.uiSound(RpgSounds.DONE.event(), 1.0F, 0.65F);
            }
        }
    }
}
