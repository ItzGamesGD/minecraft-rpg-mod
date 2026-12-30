package dev.itzgamesgd.rpgmod.client.gear.smithing;

import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Proposal E — Stage Showcase (무대 연출):
 * The surroundings dim into a theatrical vignette while a vertical spotlight illuminates the large spinning 3D weapon.
 * Success bursts grade-colored light behind the weapon and drops a bold oversized +N / grade crest from above.
 */
final class StageShowcaseLook implements SmithingLook {
    static final StageShowcaseLook INSTANCE = new StageShowcaseLook();

    private StageShowcaseLook() {
    }

    @Override
    public SmithingProposal proposal() {
        return SmithingProposal.E;
    }

    @Override
    public void drawBackdrop(GuiGraphicsExtractor g, SmithingContext ctx) {
        // Theatrical dark velvet dimming — deepens smoothly during animation (never flashes white).
        float dim = ctx.anim().isPlaying()
                ? 0.62F + 0.18F * Mth.sin(ctx.anim().progress() * Mth.PI)
                : (ctx.buttonHovered() && ctx.view().ready() ? 0.56F : 0.46F);
        g.fillGradient(0, 0, g.guiWidth(), g.guiHeight(),
                SmithingDraw.argb(0x05060B, dim),
                SmithingDraw.argb(0x0A0B14, dim + 0.12F));
    }

    @Override
    public void drawStage(GuiGraphicsExtractor g, SmithingContext ctx) {
        int sx = ctx.stageX(), sy = ctx.stageY(), sw = ctx.stageW(), sh = ctx.stageH();
        int cx = sx + sw / 2;
        int cy = sy + 50;
        SmithingGrade grade = ctx.displayGrade();
        float richness = grade.richness();
        boolean hover = ctx.buttonHovered() && ctx.view().ready() && !ctx.anim().isPlaying();

        // Deep velvet black stage box so the spinning 3D model pops cleanly.
        int deepTop = 0x07080E;
        int deepBot = SmithingDraw.lerpRgb(0x11131E, grade.deep(), 0.25F + richness * 0.42F);
        g.fillGradient(sx, sy, sx + sw, sy + sh, SmithingDraw.argb(deepTop, 0.98F), SmithingDraw.argb(deepBot, 0.98F));
        g.outline(sx, sy, sw, sh, SmithingDraw.argb(grade.primary(), 0.52F + richness * 0.45F));

        // Vertical spotlight cone from top center (tightens & brightens on hover or climax).
        float beamAlpha = 0.48F + richness * 0.24F + (hover ? 0.20F : 0.0F);
        int beamW = hover ? 82 : 96;
        if (ctx.anim().isPlaying()) {
            float t = ctx.anim().progress();
            beamAlpha = 0.58F + 0.34F * Mth.sin(t * Mth.PI);
            beamW = Math.round(Mth.lerp(Mth.sin(t * Mth.PI), 96.0F, 124.0F));
        }
        SmithingDraw.sprite(g, SmithingDraw.SPOTLIGHT, cx - beamW / 2, sy + 1, beamW, sh - 22,
                SmithingDraw.argb(grade.primary(), beamAlpha));
        // Secondary cathedral beams for high grades (A/S) or breakthrough climax.
        if (richness >= 0.6F || ctx.isBreakingThrough()) {
            float sideAlpha = ctx.isBreakingThrough() ? 0.45F : 0.22F + richness * 0.24F;
            SmithingDraw.sprite(g, SmithingDraw.SPOTLIGHT, cx - 72, sy + 1, 56, sh - 24, SmithingDraw.argb(grade.highlight(), sideAlpha));
            SmithingDraw.sprite(g, SmithingDraw.SPOTLIGHT, cx + 16, sy + 1, 56, sh - 24, SmithingDraw.argb(grade.highlight(), sideAlpha));
        }

        // Illuminated elliptical pedestal strip under the floating 3D weapon.
        int pedW = 92 + Math.round(richness * 26);
        g.fill(cx - pedW / 2, sy + sh - 27, cx + pedW / 2, sy + sh - 25, SmithingDraw.argb(grade.primary(), 0.72F));
        g.fill(cx - pedW / 3, sy + sh - 26, cx + pedW / 3, sy + sh - 25, SmithingDraw.argb(grade.highlight(), 0.9F));

        // Grade-colored burst ring behind the weapon during enhance / breakthrough climax.
        float burstProgress = -1.0F;
        if (ctx.isEnhancing() && ctx.anim().progress() >= 0.38F) {
            burstProgress = (ctx.anim().progress() - 0.38F) / 0.62F;
        } else if (ctx.isBreakingThrough() && ctx.anim().progress() >= 0.42F) {
            burstProgress = (ctx.anim().progress() - 0.42F) / 0.58F;
        }
        if (burstProgress >= 0.0F) {
            float fade = 1.0F - burstProgress * burstProgress;
            int radius = Math.round(30 + SmithingDraw.easeOutCubic(burstProgress) * (ctx.isBreakingThrough() ? 58 : 42));
            SmithingDraw.halo(g, cx, cy, radius, grade.primary(), fade * 0.78F);
            SmithingDraw.burst(g, cx, cy, radius * 2, grade.highlight(), fade * 0.72F);
        } else {
            SmithingDraw.halo(g, cx, cy, 34 + Math.round(richness * 14), grade.primary(), 0.24F + richness * 0.22F + (hover ? 0.14F : 0.0F));
        }

        // Large hero 3D weapon spinning smoothly center-stage.
        float spinSpeed = hover ? 85.0F : 42.0F;
        float yaw = ctx.timeSec() * spinSpeed;
        float zoom = 1.18F;
        if (ctx.anim().isPlaying()) {
            float t = ctx.anim().progress();
            yaw += SmithingDraw.easeInOutQuad(t) * (ctx.isBreakingThrough() ? 540.0F : 360.0F);
            zoom = 1.18F + 0.22F * Mth.sin(t * Mth.PI);
        }
        float bob = Mth.sin(ctx.timeSec() * 2.0F) * 2.5F;
        SmithingDraw.weapon3D(g, ctx.displayWeapon(), cx, Math.round(cy + bob), 84, yaw, 10.0F, 0.0F, zoom);

        // Ambient floating stage motes.
        int motes = 8 + Math.round(richness * 10);
        for (int i = 0; i < motes; i++) {
            float phase = (ctx.timeSec() * 0.32F + i * 0.37F) % 1.0F;
            int mx = cx - 64 + ((i * 29) % 128);
            int my = sy + sh - 28 - Math.round(phase * (sh - 36));
            float ma = Mth.sin(phase * Mth.PI) * (0.4F + richness * 0.45F);
            SmithingDraw.sprite(g, SmithingDraw.SPARK, mx, my, 5, 5, SmithingDraw.argb(grade.highlight(), ma));
        }

        // Dramatic oversized drop-in number (+N or Grade Crest) during climax!
        if (burstProgress >= 0.0F) {
            float drop = SmithingDraw.easeOutCubic(Math.min(1.0F, burstProgress * 2.2F));
            float stampScale = Mth.lerp(drop, 2.9F, 1.95F);
            float stampY = Mth.lerp(drop, sy + 14.0F, sy + 36.0F);
            float stampAlpha = burstProgress < 0.78F ? 1.0F : Math.max(0.0F, 1.0F - (burstProgress - 0.78F) / 0.22F);
            Component emblem = ctx.isBreakingThrough()
                    ? Component.translatable("screen.rpgmod.smithing.grade", grade.letter())
                    : Component.literal("+" + ctx.anim().toState().level());
            SmithingDraw.bigCenteredText(g, ctx.font(), emblem, cx + 1, stampY + 1, stampScale, SmithingDraw.argb(0x050508, stampAlpha * 0.85F));
            SmithingDraw.bigCenteredText(g, ctx.font(), emblem, cx, stampY, stampScale, SmithingDraw.argb(grade.highlight(), stampAlpha));
        }

        // Clean minimalist top corners: grade badge + sleek +level pill.
        SmithingDraw.gradeBadge(g, ctx.font(), grade, sx + 6, sy + 6);
        Component lvl = Component.literal("+" + ctx.displayLevel());
        SmithingDraw.bigCenteredText(g, ctx.font(), lvl, sx + sw - 20, sy + 13, 1.25F, SmithingDraw.argb(grade.highlight(), 1.0F));

        SmithingDraw.drawStageCaption(g, ctx, 0x080A12, grade.primary());
    }

    @Override
    public void drawProgress(GuiGraphicsExtractor g, SmithingContext ctx, int x, int y, int width) {
        // Sleek minimal stage light-bar segmented by step.
        int max = Math.max(1, ctx.view().maxLevel());
        int level = ctx.displayLevel();
        SmithingGrade grade = ctx.displayGrade();
        int gap = 2;
        int segW = Math.max(8, (width - gap * (max - 1)) / max);
        int totalW = segW * max + gap * (max - 1);
        int startX = x + (width - totalW) / 2;

        for (int i = 0; i < max; i++) {
            int sx = startX + i * (segW + gap);
            boolean lit = i < level;
            boolean next = i == level && ctx.buttonHovered() && ctx.view().ready() && !ctx.isBreakthroughReady();
            int col = lit ? grade.primary() : (next ? grade.highlight() : 0x262A3A);
            g.fill(sx, y + 6, sx + segW, y + 11, SmithingDraw.argb(col, lit ? 0.96F : (next ? 0.65F : 0.75F)));
            if (lit) {
                g.fill(sx, y + 6, sx + segW, y + 7, SmithingDraw.argb(grade.highlight(), 0.9F));
            }
        }
    }

    @Override
    public void drawCostCard(GuiGraphicsExtractor g, SmithingContext ctx, int x, int y, int width, int height, SmithingView.Cost cost) {
        SmithingDraw.themedCostCard(g, ctx, x, y, width, height, cost, 0x0D101B, ctx.displayGrade().primary());
    }

    @Override
    public void tickSoundCues(SmithingContext ctx) {
        if (ctx.isEnhancing()) {
            if (ctx.anim().consumeCue(0, 0.12F)) SmithingDraw.uiSound(RpgSounds.GATHER.event(), 1.1F, 0.45F);
            if (ctx.anim().consumeCue(1, 0.40F)) {
                SmithingDraw.uiSound(RpgSounds.FINISHER.event(), 1.15F, 0.6F);
                SmithingDraw.uiSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.3F, 0.65F);
            }
        } else if (ctx.isBreakingThrough()) {
            if (ctx.anim().consumeCue(0, 0.10F)) SmithingDraw.uiSound(RpgSounds.GATHER.event(), 0.85F, 0.55F);
            if (ctx.anim().consumeCue(1, 0.44F)) {
                SmithingDraw.uiSound(RpgSounds.FINISHER.event(), 0.95F, 0.7F);
                SmithingDraw.uiSound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F, 0.7F);
            }
        }
    }
}
