package dev.itzgamesgd.rpgmod.client.gear.smithing;

import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Proposal C — Star Path (별자리 길):
 * Steps +1 to +10 trace a sweeping constellation arc across a deep night sky.
 * Success sends a shooting star to ignite the next node and connect the line; breakthrough opens a new constellation.
 */
final class StarPathLook implements SmithingLook {
    static final StarPathLook INSTANCE = new StarPathLook();

    /** Normalized (0..1) constellation coordinates forming an elegant celestial arch around the center weapon. */
    private static final float[][] ARC = {
            {0.08F, 0.66F}, {0.15F, 0.44F}, {0.23F, 0.27F}, {0.34F, 0.19F}, {0.46F, 0.15F},
            {0.58F, 0.18F}, {0.69F, 0.24F}, {0.79F, 0.36F}, {0.87F, 0.52F}, {0.93F, 0.31F}
    };

    private StarPathLook() {
    }

    @Override
    public SmithingProposal proposal() {
        return SmithingProposal.C;
    }

    @Override
    public void drawBackdrop(GuiGraphicsExtractor g, SmithingContext ctx) {
        g.fillGradient(0, 0, g.guiWidth(), g.guiHeight(), 0x55060916, 0x800E1329);
    }

    @Override
    public void drawStage(GuiGraphicsExtractor g, SmithingContext ctx) {
        int sx = ctx.stageX(), sy = ctx.stageY(), sw = ctx.stageW(), sh = ctx.stageH();
        int cx = sx + sw / 2;
        int cy = sy + 56;
        SmithingGrade grade = ctx.displayGrade();
        float richness = grade.richness();
        boolean hover = ctx.buttonHovered() && ctx.view().ready() && !ctx.anim().isPlaying();

        // Deep midnight observatory sky with grade-tinted nebula glow.
        int topSky = 0x070B18;
        int botSky = SmithingDraw.lerpRgb(0x111A34, grade.deep(), 0.22F + richness * 0.45F);
        g.fillGradient(sx, sy, sx + sw, sy + sh, SmithingDraw.argb(topSky, 0.97F), SmithingDraw.argb(botSky, 0.97F));
        g.outline(sx, sy, sw, sh, SmithingDraw.argb(grade.primary(), 0.55F + richness * 0.4F));

        // Nebula wash (subtle for E, rich radiant band for A/S).
        SmithingDraw.halo(g, cx, cy - 4, 62 + Math.round(richness * 20), grade.primary(), 0.14F + richness * 0.28F);

        // Softly twinkling distant background starfield (slow sine, zero strobing).
        int bgStars = 20 + Math.round(richness * 18);
        for (int i = 0; i < bgStars; i++) {
            float fx = ((i * 37 + 13) % 97) / 97.0F;
            float fy = ((i * 53 + 7) % 73) / 73.0F;
            int bx = sx + 6 + Math.round(fx * (sw - 12));
            int by = sy + 6 + Math.round(fy * (sh - 30));
            float twinkle = 0.35F + 0.45F * (0.5F + 0.5F * Mth.sin(ctx.timeSec() * 1.4F + i * 1.9F));
            int col = i % 4 == 0 ? grade.highlight() : 0xDCE8FF;
            g.fill(bx, by, bx + (i % 5 == 0 ? 2 : 1), by + (i % 5 == 0 ? 2 : 1), SmithingDraw.argb(col, twinkle));
        }

        // Compute constellation node positions (drifting upward/resetting cleanly during breakthrough).
        int max = Math.min(ARC.length, Math.max(1, ctx.view().maxLevel()));
        int level = ctx.displayLevel();
        float btShiftY = 0.0F;
        float starAlpha = 1.0F;
        if (ctx.isBreakingThrough()) {
            float t = ctx.anim().progress();
            if (t < 0.56F) {
                float u = Math.max(0.0F, (t - 0.32F) / 0.24F);
                btShiftY = -u * 26.0F;
                starAlpha = 1.0F - u;
            } else {
                float u = (t - 0.56F) / 0.44F;
                btShiftY = (1.0F - SmithingDraw.easeOutCubic(u)) * 22.0F;
                starAlpha = SmithingDraw.easeOutCubic(u);
            }
        }

        float[] nx = new float[max];
        float[] ny = new float[max];
        for (int i = 0; i < max; i++) {
            nx[i] = sx + 8 + ARC[i][0] * (sw - 16);
            ny[i] = sy + 6 + ARC[i][1] * (sh - 34) + btShiftY;
        }

        // Draw constellation lines connecting reached stars.
        for (int i = 0; i < max - 1; i++) {
            boolean connected = (i + 1) < level;
            boolean animatingLink = ctx.isEnhancing() && (i + 1) == (ctx.anim().toState().level() - 1) && ctx.anim().progress() >= 0.45F;
            if (connected || animatingLink) {
                SmithingDraw.line(g, nx[i], ny[i], nx[i + 1], ny[i + 1], 2, SmithingDraw.argb(grade.primary(), 0.85F * starAlpha));
                SmithingDraw.line(g, nx[i], ny[i], nx[i + 1], ny[i + 1], 1, SmithingDraw.argb(grade.highlight(), 0.75F * starAlpha));
            } else {
                SmithingDraw.line(g, nx[i], ny[i], nx[i + 1], ny[i + 1], 1, SmithingDraw.argb(0x6E7FA8, 0.28F * starAlpha));
            }
        }

        // Hover preview dashed star-link to the next node.
        if (hover && !ctx.isBreakthroughReady() && level > 0 && level < max) {
            SmithingDraw.dashedLine(g, nx[level - 1], ny[level - 1], nx[level], ny[level],
                    SmithingDraw.argb(grade.highlight(), 0.85F), ctx.timeSec());
        }

        // Draw each star node along the path.
        for (int i = 0; i < max; i++) {
            boolean lit = i < level;
            boolean hoverNext = hover && !ctx.isBreakthroughReady() && i == level;
            int ix = Math.round(nx[i]);
            int iy = Math.round(ny[i]);
            if (lit) {
                SmithingDraw.halo(g, ix, iy, 9 + Math.round(richness * 4), grade.primary(), 0.42F * starAlpha);
                SmithingDraw.sprite(g, SmithingDraw.STAR_LIT, ix - 7, iy - 7, 14, 14, SmithingDraw.argb(grade.highlight(), starAlpha));
            } else {
                SmithingDraw.sprite(g, SmithingDraw.STAR_DIM, ix - 6, iy - 6, 12, 12,
                        SmithingDraw.argb(hoverNext ? grade.highlight() : 0x8C9EC4, (hoverNext ? 0.95F : 0.65F) * starAlpha));
            }
        }

        // Shooting comet traveling to ignite the new star during enhance animation.
        if (ctx.isEnhancing()) {
            float t = ctx.anim().progress();
            int targetIdx = Math.clamp(ctx.anim().toState().level() - 1, 0, max - 1);
            float fromX = targetIdx > 0 ? nx[targetIdx - 1] : cx;
            float fromY = targetIdx > 0 ? ny[targetIdx - 1] : cy;
            if (t < 0.48F) {
                float u = SmithingDraw.easeInOutQuad(t / 0.48F);
                float px = Mth.lerp(u, fromX, nx[targetIdx]);
                float py = Mth.lerp(u, fromY, ny[targetIdx]);
                SmithingDraw.line(g, fromX, fromY, px, py, 2, SmithingDraw.argb(grade.highlight(), 0.9F));
                SmithingDraw.burst(g, Math.round(px), Math.round(py), 22, grade.highlight(), 0.9F);
            } else {
                float u = (t - 0.48F) / 0.52F;
                int size = Math.round(24 + SmithingDraw.easeOutCubic(u) * 38);
                SmithingDraw.burst(g, Math.round(nx[targetIdx]), Math.round(ny[targetIdx]), size, grade.primary(), (1.0F - u * u) * 0.92F);
            }
        } else if (ctx.isBreakingThrough()) {
            float t = ctx.anim().progress();
            if (t >= 0.45F) {
                float u = (t - 0.45F) / 0.55F;
                int size = Math.round(40 + SmithingDraw.easeOutCubic(u) * 62);
                SmithingDraw.burst(g, cx, cy, size, grade.highlight(), (1.0F - u * u) * 0.85F);
            }
        }

        // Floating 3D weapon nestled beneath the constellation arch.
        float yaw = ctx.timeSec() * 28.0F + (ctx.anim().isPlaying() ? ctx.anim().progress() * 240.0F : 0.0F);
        float bob = Mth.sin(ctx.timeSec() * 1.9F) * 2.0F;
        SmithingDraw.weapon3D(g, ctx.displayWeapon(), cx, Math.round(cy + 4 + bob), 66, yaw, 12.0F, 0.0F, 1.0F);

        SmithingDraw.gradeBadge(g, ctx.font(), grade, sx + 6, sy + 6);
        Component starCount = Component.literal("★ " + level + " / " + max);
        g.text(ctx.font(), starCount, sx + sw - ctx.font().width(starCount) - 8, sy + 8, SmithingDraw.argb(grade.highlight(), 1.0F));

        SmithingDraw.drawStageCaption(g, ctx, 0x090F22, grade.primary());
    }

    @Override
    public void drawProgress(GuiGraphicsExtractor g, SmithingContext ctx, int x, int y, int width) {
        int max = Math.max(1, ctx.view().maxLevel());
        int level = ctx.displayLevel();
        SmithingGrade grade = ctx.displayGrade();
        int step = Math.min(24, (width - 16) / Math.max(1, max - 1));
        int startX = x + (width - step * (max - 1)) / 2;
        int cy = y + 8;

        for (int i = 0; i < max - 1; i++) {
            boolean lit = (i + 1) < level;
            g.fill(startX + i * step, cy, startX + (i + 1) * step, cy + 1,
                    SmithingDraw.argb(lit ? grade.primary() : 0x3A4566, lit ? 0.9F : 0.55F));
        }
        for (int i = 0; i < max; i++) {
            int sx = startX + i * step;
            boolean lit = i < level;
            SmithingDraw.sprite(g, lit ? SmithingDraw.STAR_LIT : SmithingDraw.STAR_DIM, sx - 6, cy - 6, 12, 12,
                    SmithingDraw.argb(lit ? grade.highlight() : 0x7A8DB5, lit ? 1.0F : 0.7F));
        }
    }

    @Override
    public void drawCostCard(GuiGraphicsExtractor g, SmithingContext ctx, int x, int y, int width, int height, SmithingView.Cost cost) {
        SmithingDraw.themedCostCard(g, ctx, x, y, width, height, cost, 0x0D1429, ctx.displayGrade().primary());
    }

    @Override
    public void tickSoundCues(SmithingContext ctx) {
        if (ctx.isEnhancing()) {
            if (ctx.anim().consumeCue(0, 0.15F)) SmithingDraw.uiSound(RpgSounds.SPARK.event(), 1.35F, 0.45F);
            if (ctx.anim().consumeCue(1, 0.48F)) SmithingDraw.uiSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.4F, 0.75F);
        } else if (ctx.isBreakingThrough()) {
            if (ctx.anim().consumeCue(0, 0.18F)) SmithingDraw.uiSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.1F, 0.65F);
            if (ctx.anim().consumeCue(1, 0.56F)) {
                SmithingDraw.uiSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.55F, 0.85F);
                SmithingDraw.uiSound(RpgSounds.DONE.event(), 1.1F, 0.6F);
            }
        }
    }
}
