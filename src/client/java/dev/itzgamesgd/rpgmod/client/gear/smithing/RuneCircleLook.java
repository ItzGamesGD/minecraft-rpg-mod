package dev.itzgamesgd.rpgmod.client.gear.smithing;

import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Proposal B — Rune Circle (룬 마법진):
 * Multi-layered concentric arcane rings counter-rotate behind the floating 3D weapon.
 * Each enhancement ignites rings layer by layer and draws radiant energy inward to the weapon.
 */
final class RuneCircleLook implements SmithingLook {
    static final RuneCircleLook INSTANCE = new RuneCircleLook();

    private RuneCircleLook() {
    }

    @Override
    public SmithingProposal proposal() {
        return SmithingProposal.B;
    }

    @Override
    public void drawBackdrop(GuiGraphicsExtractor g, SmithingContext ctx) {
        g.fillGradient(0, 0, g.guiWidth(), g.guiHeight(), 0x55090D1C, 0x80130C26);
    }

    @Override
    public void drawStage(GuiGraphicsExtractor g, SmithingContext ctx) {
        int sx = ctx.stageX(), sy = ctx.stageY(), sw = ctx.stageW(), sh = ctx.stageH();
        int cx = sx + sw / 2;
        int cy = sy + 49;
        SmithingGrade grade = ctx.displayGrade();
        float richness = grade.richness();
        boolean hover = ctx.buttonHovered() && ctx.view().ready() && !ctx.anim().isPlaying();

        // Deep arcane sanctuary backdrop.
        int topBg = SmithingDraw.lerpRgb(0x0D1124, grade.deep(), 0.28F + richness * 0.25F);
        int botBg = SmithingDraw.lerpRgb(0x161430, grade.deep(), 0.42F);
        g.fillGradient(sx, sy, sx + sw, sy + sh, SmithingDraw.argb(topBg, 0.96F), SmithingDraw.argb(botBg, 0.96F));
        g.outline(sx, sy, sw, sh, SmithingDraw.argb(grade.primary(), 0.55F + richness * 0.4F));

        // Subtle arcane corner brackets.
        int cornerCol = SmithingDraw.argb(grade.highlight(), 0.4F + richness * 0.45F);
        g.fill(sx + 4, sy + 4, sx + 14, sy + 5, cornerCol);
        g.fill(sx + 4, sy + 4, sx + 5, sy + 14, cornerCol);
        g.fill(sx + sw - 14, sy + 4, sx + sw - 4, sy + 5, cornerCol);
        g.fill(sx + sw - 5, sy + 4, sx + sw - 4, sy + 14, cornerCol);

        // Layer activation multipliers during enhance / breakthrough.
        float speed = hover ? 1.75F : (ctx.anim().isPlaying() ? 2.6F : 0.75F);
        float outerAlpha = 0.42F + richness * 0.28F;
        float innerAlpha = 0.36F + ctx.levelRatio() * 0.32F;
        float coreGlow = 0.22F + ctx.levelRatio() * 0.28F + (hover ? 0.16F : 0.0F);
        float ringScale = 1.0F;

        if (ctx.isEnhancing()) {
            float t = ctx.anim().progress();
            outerAlpha = 0.55F + 0.42F * Mth.sin(Math.min(1.0F, t * 2.2F) * Mth.PI);
            innerAlpha = t > 0.25F ? 0.5F + 0.48F * Mth.sin(Math.min(1.0F, (t - 0.25F) * 1.9F) * Mth.PI) : innerAlpha;
            coreGlow = 0.35F + 0.52F * Mth.sin(Math.max(0.0F, t - 0.35F) / 0.65F * Mth.PI);
        } else if (ctx.isBreakingThrough()) {
            float t = ctx.anim().progress();
            outerAlpha = 0.85F;
            innerAlpha = 0.90F;
            ringScale = 1.0F + 0.16F * Mth.sin(t * Mth.PI);
            coreGlow = 0.45F + 0.45F * Mth.sin(t * Mth.PI);
        }

        // Layer 1: Outer counter-clockwise rune circle.
        float rot1 = ctx.timeSec() * 0.35F * speed;
        SmithingDraw.rotatedSprite(g, SmithingDraw.RUNE_OUTER, cx, cy, 94.0F * ringScale, rot1,
                SmithingDraw.argb(grade.primary(), outerAlpha));

        // Layer 2: Middle clockwise hexagram seal.
        float rot2 = -ctx.timeSec() * 0.58F * speed;
        SmithingDraw.rotatedSprite(g, SmithingDraw.RUNE_INNER, cx, cy, 66.0F * ringScale, rot2,
                SmithingDraw.argb(grade.highlight(), innerAlpha));

        // Layer 3 (high grades C–S or breakthrough): extra ornate inner counter-seal.
        if (richness >= 0.4F || ctx.isBreakingThrough()) {
            float extraAlpha = ctx.isBreakingThrough() ? 0.78F : 0.25F + richness * 0.55F;
            SmithingDraw.rotatedSprite(g, SmithingDraw.RUNE_OUTER, cx, cy, 46.0F * ringScale, rot1 * 1.9F,
                    SmithingDraw.argb(grade.highlight(), extraAlpha));
        }

        // Radial step nodes orbiting the magic circle (+1..+10).
        int max = Math.max(1, ctx.view().maxLevel());
        int level = ctx.displayLevel();
        float nodeRadius = 42.0F * ringScale;
        for (int i = 0; i < max; i++) {
            float ang = -Mth.HALF_PI + (Mth.TWO_PI * i) / max + rot1 * 0.25F;
            int nx = Math.round(cx + Mth.cos(ang) * nodeRadius);
            int ny = Math.round(cy + Mth.sin(ang) * nodeRadius);
            boolean lit = i < level || (ctx.isBreakingThrough() && ctx.anim().progress() < 0.56F);
            boolean target = i == level && hover && !ctx.isBreakthroughReady();
            if (target) {
                SmithingDraw.dashedLine(g, cx, cy, nx, ny, SmithingDraw.argb(grade.highlight(), 0.55F), ctx.timeSec());
            }
            if (lit) {
                SmithingDraw.sprite(g, SmithingDraw.SPARK, nx - 4, ny - 4, 8, 8, SmithingDraw.argb(grade.highlight(), 0.95F));
            } else {
                g.fill(nx - 1, ny - 1, nx + 2, ny + 2, SmithingDraw.argb(grade.primary(), target ? 0.85F : 0.35F));
            }
        }

        // Converging arcane energy streams during enhance/breakthrough.
        if (ctx.isEnhancing() || ctx.isBreakingThrough()) {
            float t = ctx.anim().progress();
            if (t >= 0.25F && t <= 0.82F) {
                float ct = (t - 0.25F) / 0.57F;
                float r = Mth.lerp(SmithingDraw.easeInOutQuad(ct), 48.0F, 4.0F);
                int streams = ctx.isBreakingThrough() ? 12 : 8;
                for (int i = 0; i < streams; i++) {
                    float a = (Mth.TWO_PI * i) / streams + ct * 2.4F;
                    int px = Math.round(cx + Mth.cos(a) * r);
                    int py = Math.round(cy + Mth.sin(a) * r);
                    SmithingDraw.sprite(g, SmithingDraw.SPARK, px - 3, py - 3, 7, 7,
                            SmithingDraw.argb(grade.highlight(), 0.92F * (1.0F - ct * 0.4F)));
                }
            }
            if (t >= 0.52F) {
                float bt = (t - 0.52F) / 0.48F;
                int size = Math.round(32 + SmithingDraw.easeOutCubic(bt) * (ctx.isBreakingThrough() ? 66 : 44));
                SmithingDraw.burst(g, cx, cy, size, grade.primary(), (1.0F - bt * bt) * 0.86F);
            }
        }

        // Soft localized central glow + gently floating 3D weapon.
        SmithingDraw.halo(g, cx, cy, 34 + Math.round(richness * 10), grade.primary(), coreGlow);
        float bob = Mth.sin(ctx.timeSec() * 2.1F) * 2.5F;
        float yaw = ctx.timeSec() * (hover ? 72.0F : 32.0F) + (ctx.anim().isPlaying() ? ctx.anim().progress() * 360.0F : 0.0F);
        SmithingDraw.weapon3D(g, ctx.displayWeapon(), cx, Math.round(cy + bob), 74, yaw, 10.0F, 0.0F, 1.04F);

        SmithingDraw.gradeBadge(g, ctx.font(), grade, sx + 6, sy + 6);
        Component step = Component.literal("+" + level);
        SmithingDraw.bigCenteredText(g, ctx.font(), step, sx + sw - 22, sy + 13, 1.15F, SmithingDraw.argb(grade.highlight(), 1.0F));

        SmithingDraw.drawStageCaption(g, ctx, 0x0C1022, grade.primary());
    }

    @Override
    public void drawProgress(GuiGraphicsExtractor g, SmithingContext ctx, int x, int y, int width) {
        int max = Math.max(1, ctx.view().maxLevel());
        int level = ctx.displayLevel();
        SmithingGrade grade = ctx.displayGrade();
        int step = Math.min(22, (width - 14) / Math.max(1, max - 1));
        int startX = x + (width - step * (max - 1)) / 2;
        int cy = y + 8;

        // Arcane conduit line.
        g.fill(startX, cy, startX + step * (max - 1), cy + 2, SmithingDraw.argb(grade.deep(), 0.9F));
        if (level > 1) {
            g.fill(startX, cy, startX + step * Math.min(max - 1, level - 1), cy + 2, SmithingDraw.argb(grade.primary(), 0.95F));
        }
        for (int i = 0; i < max; i++) {
            int nx = startX + i * step;
            boolean lit = i < level;
            g.fill(nx - 3, cy - 3, nx + 4, cy + 4, SmithingDraw.argb(lit ? grade.primary() : 0x1A1E36, 0.95F));
            g.outline(nx - 3, cy - 3, 7, 7, SmithingDraw.argb(lit ? grade.highlight() : grade.primary(), lit ? 0.95F : 0.45F));
        }
    }

    @Override
    public void drawCostCard(GuiGraphicsExtractor g, SmithingContext ctx, int x, int y, int width, int height, SmithingView.Cost cost) {
        SmithingDraw.themedCostCard(g, ctx, x, y, width, height, cost, 0x12162B, ctx.displayGrade().primary());
    }

    @Override
    public void tickSoundCues(SmithingContext ctx) {
        if (ctx.isEnhancing()) {
            if (ctx.anim().consumeCue(0, 0.12F)) SmithingDraw.uiSound(RpgSounds.GATHER.event(), 1.05F, 0.5F);
            if (ctx.anim().consumeCue(1, 0.54F)) SmithingDraw.uiSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.25F, 0.7F);
        } else if (ctx.isBreakingThrough()) {
            if (ctx.anim().consumeCue(0, 0.10F)) SmithingDraw.uiSound(RpgSounds.GATHER.event(), 0.9F, 0.6F);
            if (ctx.anim().consumeCue(1, 0.55F)) {
                SmithingDraw.uiSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.35F, 0.8F);
                SmithingDraw.uiSound(SoundEvents.ENCHANTMENT_TABLE_USE, 1.15F, 0.65F);
            }
        }
    }
}
