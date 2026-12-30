package dev.itzgamesgd.rpgmod.client.gear.smithing;

import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Proposal D — Furnace & Casting (용광로와 주조):
 * A dwarven foundry mold frames the 3D weapon beneath a pouring crucible while a molten metal gauge fills below.
 * Success pours liquid alloy into the mold and cools with rising steam to reveal the newly gleaming weapon.
 */
final class FurnaceCastLook implements SmithingLook {
    static final FurnaceCastLook INSTANCE = new FurnaceCastLook();

    private FurnaceCastLook() {
    }

    @Override
    public SmithingProposal proposal() {
        return SmithingProposal.D;
    }

    @Override
    public void drawBackdrop(GuiGraphicsExtractor g, SmithingContext ctx) {
        g.fillGradient(0, 0, g.guiWidth(), g.guiHeight(), 0x55140D0B, 0x80261208);
    }

    @Override
    public void drawStage(GuiGraphicsExtractor g, SmithingContext ctx) {
        int sx = ctx.stageX(), sy = ctx.stageY(), sw = ctx.stageW(), sh = ctx.stageH();
        int cx = sx + sw / 2;
        SmithingGrade grade = ctx.displayGrade();
        float richness = grade.richness();
        boolean hover = ctx.buttonHovered() && ctx.view().ready() && !ctx.anim().isPlaying();

        // Alloy color shifts from raw forge orange (E) to purified liquid starlight-gold/crimson (S).
        int alloyCore = SmithingDraw.lerpRgb(0xFF8C24, grade.primary(), 0.25F + richness * 0.72F);
        int alloyBright = SmithingDraw.lerpRgb(0xFFE07A, grade.highlight(), 0.35F + richness * 0.65F);

        // Industrial foundry brick/iron wall.
        g.fillGradient(sx, sy, sx + sw, sy + sh, 0xF519161B, SmithingDraw.argb(SmithingDraw.lerpRgb(0x2B1912, grade.deep(), 0.35F), 0.96F));
        g.outline(sx, sy, sw, sh, SmithingDraw.argb(SmithingDraw.lerpRgb(0x786E78, grade.primary(), richness * 0.75F), 0.92F));

        // Flanking foundry vent grates (left & right).
        int ventGlow = SmithingDraw.argb(alloyCore, (hover ? 0.65F : 0.38F) + 0.1F * Mth.sin(ctx.timeSec() * 3.0F));
        for (int side : new int[] {-1, 1}) {
            int vx = side < 0 ? sx + 10 : sx + sw - 34;
            g.fill(vx, sy + 26, vx + 24, sy + sh - 30, 0xD0121014);
            g.outline(vx, sy + 26, 24, sh - 56, 0xAA4A4450);
            for (int row = 0; row < 5; row++) {
                int ry = sy + 32 + row * 10;
                g.fill(vx + 3, ry, vx + 21, ry + 5, ventGlow);
            }
        }

        // Central casting mold recess.
        int moldW = 104;
        int moldH = 66;
        int moldX = cx - moldW / 2;
        int moldY = sy + 26;
        g.fill(moldX, moldY, moldX + moldW, moldY + moldH, 0xE6121016);
        g.outline(moldX, moldY, moldW, moldH, SmithingDraw.argb(SmithingDraw.lerpRgb(0x665E6B, grade.primary(), 0.3F + richness * 0.6F), 0.9F));

        // Pouring crucible mounted at the top center above the mold.
        int crucibleY = sy + 1 + (hover ? 2 : 0);
        SmithingDraw.sprite(g, SmithingDraw.CRUCIBLE, cx - 32, crucibleY, 64, 28, 0xFFFFFFFF);

        // Pouring molten stream + mold fill + cooling steam during animation.
        float pourAlpha = 0.0F;
        float moldHeat = 0.16F + ctx.levelRatio() * 0.32F + (hover ? 0.18F : 0.0F);
        float steamT = -1.0F;
        if (ctx.isEnhancing() || ctx.isBreakingThrough()) {
            float t = ctx.anim().progress();
            if (t >= 0.06F && t <= 0.56F) {
                float u = (t - 0.06F) / 0.50F;
                pourAlpha = Mth.sin(u * Mth.PI);
                int streamH = Math.round(SmithingDraw.easeOutCubic(Math.min(1.0F, u * 1.8F)) * (moldH - 6));
                int streamW = ctx.isBreakingThrough() ? 10 : 6;
                g.fill(cx - streamW / 2, moldY - 2, cx + streamW / 2, moldY + streamH, SmithingDraw.argb(alloyCore, 0.92F * pourAlpha));
                g.fill(cx - 1, moldY - 2, cx + 2, moldY + streamH, SmithingDraw.argb(alloyBright, 0.95F * pourAlpha));
                // Rising molten pool inside the mold.
                int fillH = Math.round(u * (moldH - 8));
                g.fillGradient(moldX + 2, moldY + moldH - 2 - fillH, moldX + moldW - 2, moldY + moldH - 2,
                        SmithingDraw.argb(alloyBright, 0.52F * pourAlpha), SmithingDraw.argb(alloyCore, 0.72F * pourAlpha));
                moldHeat = 0.75F;
            }
            if (t >= 0.50F) {
                steamT = (t - 0.50F) / 0.50F;
                moldHeat = Math.max(0.25F, 0.85F * (1.0F - steamT));
            }
        }

        // Warm foundry glow inside the mold behind the 3D weapon.
        SmithingDraw.halo(g, cx, moldY + moldH / 2, 34 + Math.round(richness * 10), alloyCore, moldHeat);

        // 3D Weapon standing upright inside the casting mold.
        float yaw = ctx.timeSec() * (hover ? 52.0F : 22.0F);
        float zoom = ctx.isBreakingThrough() && ctx.anim().progress() > 0.56F ? 1.12F : 1.0F;
        SmithingDraw.weapon3D(g, ctx.displayWeapon(), cx, moldY + moldH / 2, 66, yaw, 6.0F, 0.0F, zoom);

        // Cooling steam puffs + post-quench gleam.
        if (steamT >= 0.0F) {
            float fade = 1.0F - steamT * steamT;
            for (int i = 0; i < 10; i++) {
                float sxOff = (i - 4.5F) * 9.0F + Mth.sin(steamT * 4.0F + i) * 4.0F;
                float syOff = -steamT * (28.0F + (i % 3) * 10.0F);
                SmithingDraw.halo(g, Math.round(cx + sxOff), Math.round(moldY + moldH - 12 + syOff), 11, 0xDCE6F2, 0.36F * fade);
            }
            if (steamT < 0.75F) {
                float shine = 1.0F - steamT / 0.75F;
                SmithingDraw.burst(g, cx, moldY + moldH / 2, Math.round(30 + steamT * 42), alloyBright, shine * 0.82F);
            }
        }

        SmithingDraw.gradeBadge(g, ctx.font(), grade, sx + 6, sy + 6);
        Component gaugeTag = Component.literal(Math.round(ctx.levelRatio() * 100) + "%");
        g.text(ctx.font(), gaugeTag, sx + sw - ctx.font().width(gaugeTag) - 8, sy + 8, SmithingDraw.argb(alloyBright, 1.0F));

        SmithingDraw.drawStageCaption(g, ctx, 0x161216, alloyCore);
    }

    @Override
    public void drawProgress(GuiGraphicsExtractor g, SmithingContext ctx, int x, int y, int width) {
        // Continuous glowing molten metal gauge with tick marks for +1..+10.
        SmithingGrade grade = ctx.displayGrade();
        float ratio = ctx.levelRatio();
        int alloyCore = SmithingDraw.lerpRgb(0xFF8C24, grade.primary(), 0.25F + grade.richness() * 0.72F);
        int alloyBright = SmithingDraw.lerpRgb(0xFFE07A, grade.highlight(), 0.35F + grade.richness() * 0.65F);

        int barX = x + 2;
        int barY = y + 3;
        int barW = width - 4;
        int barH = 11;
        g.fill(barX, barY, barX + barW, barY + barH, 0xE6141116);
        int fillW = Math.round((barW - 2) * ratio);
        if (fillW > 0) {
            g.fillGradient(barX + 1, barY + 1, barX + 1 + fillW, barY + barH - 1,
                    SmithingDraw.argb(alloyBright, 0.96F), SmithingDraw.argb(alloyCore, 0.96F));
            // Subtle flowing molten highlight crest.
            int crestX = barX + 1 + Math.round(((ctx.timeSec() * 0.45F) % 1.0F) * Math.max(1, fillW - 10));
            g.fill(crestX, barY + 2, Math.min(barX + 1 + fillW, crestX + 10), barY + 4, 0x99FFF4CC);
        }
        // Hover next-step molten preview segment.
        if (ctx.buttonHovered() && ctx.view().ready() && !ctx.isBreakthroughReady()) {
            int max = Math.max(1, ctx.view().maxLevel());
            int nextW = Math.round((barW - 2) * Math.min(1.0F, (ctx.displayLevel() + 1) / (float) max));
            g.fill(barX + 1 + fillW, barY + 1, barX + 1 + nextW, barY + barH - 1, SmithingDraw.argb(alloyBright, 0.38F));
        }
        int max = Math.max(1, ctx.view().maxLevel());
        for (int i = 1; i < max; i++) {
            int tx = barX + 1 + Math.round((barW - 2) * (i / (float) max));
            g.fill(tx, barY + 1, tx + 1, barY + barH - 1, 0x80120E12);
        }
        g.outline(barX, barY, barW, barH, SmithingDraw.argb(alloyCore, 0.85F));
    }

    @Override
    public void drawCostCard(GuiGraphicsExtractor g, SmithingContext ctx, int x, int y, int width, int height, SmithingView.Cost cost) {
        SmithingDraw.themedCostCard(g, ctx, x, y, width, height, cost, 0x1A161C, 0xB87032);
    }

    @Override
    public void tickSoundCues(SmithingContext ctx) {
        if (ctx.isEnhancing()) {
            if (ctx.anim().consumeCue(0, 0.08F)) SmithingDraw.uiSound(RpgSounds.FLAMES.event(), 0.95F, 0.5F);
            if (ctx.anim().consumeCue(1, 0.52F)) SmithingDraw.uiSound(SoundEvents.LAVA_EXTINGUISH, 1.25F, 0.45F);
            if (ctx.anim().consumeCue(2, 0.68F)) SmithingDraw.uiSound(SoundEvents.ANVIL_USE, 1.3F, 0.5F);
        } else if (ctx.isBreakingThrough()) {
            if (ctx.anim().consumeCue(0, 0.08F)) SmithingDraw.uiSound(RpgSounds.FLAMES.event(), 0.85F, 0.6F);
            if (ctx.anim().consumeCue(1, 0.50F)) SmithingDraw.uiSound(SoundEvents.LAVA_EXTINGUISH, 1.0F, 0.55F);
            if (ctx.anim().consumeCue(2, 0.64F)) {
                SmithingDraw.uiSound(SoundEvents.ANVIL_USE, 0.78F, 0.65F);
                SmithingDraw.uiSound(RpgSounds.DONE.event(), 1.05F, 0.6F);
            }
        }
    }
}
