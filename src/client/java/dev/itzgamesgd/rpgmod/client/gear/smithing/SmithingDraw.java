package dev.itzgamesgd.rpgmod.client.gear.smithing;

import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * Lightweight 60fps 2D/3D GUI drawing helpers shared by proposals A–E.
 * Avoids per-frame allocations and full-screen white flashes (photosensitivity safe).
 */
public final class SmithingDraw {
    public static final Identifier ANVIL = RpgIds.id("smithing/anvil");
    public static final Identifier HAMMER = RpgIds.id("smithing/hammer");
    public static final Identifier RUNE_OUTER = RpgIds.id("smithing/rune_circle_outer");
    public static final Identifier RUNE_INNER = RpgIds.id("smithing/rune_circle_inner");
    public static final Identifier STAR_LIT = RpgIds.id("smithing/star_node");
    public static final Identifier STAR_DIM = RpgIds.id("smithing/star_node_dim");
    public static final Identifier CRUCIBLE = RpgIds.id("smithing/crucible");
    public static final Identifier SPOTLIGHT = RpgIds.id("smithing/spotlight_beam");
    public static final Identifier HALO = RpgIds.id("smithing/radial_halo");
    public static final Identifier SPARK = RpgIds.id("smithing/spark_dot");
    public static final Identifier SLOT_GLOW = RpgIds.id("vfx/ui_slot_glow");
    public static final Identifier COMBINE_FLASH = RpgIds.id("vfx/ui_combine_flash");

    private SmithingDraw() {
    }

    public static int argb(int rgb, float alpha) {
        int a = Math.clamp(Math.round(alpha * 255.0F), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    public static int lerpRgb(int a, int b, float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = Math.round(Mth.lerp(t, ar, br));
        int g = Math.round(Mth.lerp(t, ag, bg));
        int bl = Math.round(Mth.lerp(t, ab, bb));
        return (r << 16) | (g << 8) | bl;
    }

    public static float easeOutCubic(float t) {
        float u = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - u * u * u;
    }

    public static float easeInOutQuad(float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        return t < 0.5F ? 2.0F * t * t : 1.0F - (-2.0F * t + 2.0F) * (-2.0F * t + 2.0F) * 0.5F;
    }

    public static void sprite(GuiGraphicsExtractor g, Identifier id, int x, int y, int w, int h, int argb) {
        if ((argb >>> 24) == 0 || w <= 0 || h <= 0) return;
        g.blitSprite(RenderPipelines.GUI_TEXTURED, id, x, y, w, h, argb);
    }

    /** Draws a sprite rotated around its center using GPU matrix transforms. */
    public static void rotatedSprite(GuiGraphicsExtractor g, Identifier id, float cx, float cy, float size, float angleRad, int argb) {
        if ((argb >>> 24) == 0 || size <= 1.0F) return;
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().rotate(angleRad);
        int half = Math.round(size * 0.5F);
        int full = half * 2;
        g.blitSprite(RenderPipelines.GUI_TEXTURED, id, -half, -half, full, full, argb);
        g.pose().popMatrix();
    }

    /** Draws the weapon's real 3D model inside a square viewport centered at (cx, cy). */
    public static void weapon3D(GuiGraphicsExtractor g, ItemStack stack, int cx, int cy, int boxSize,
                                float yawDeg, float pitchDeg, float rollDeg, float zoom) {
        if (stack.isEmpty() || boxSize < 8) return;
        int half = boxSize / 2;
        g.guiRenderState.addPicturesInPictureState(new WeaponPreviewRenderer.State(
                stack, yawDeg, pitchDeg, rollDeg, zoom,
                cx - half, cy - half, cx + half, cy + half));
    }

    /** Draws a smooth radial halo localized around (cx, cy). Never covers the whole screen in white. */
    public static void halo(GuiGraphicsExtractor g, int cx, int cy, int radius, int rgb, float alpha) {
        int d = radius * 2;
        sprite(g, HALO, cx - radius, cy - radius, d, d, argb(rgb, Mth.clamp(alpha, 0.0F, 0.92F)));
    }

    /** Draws a localized starburst bloom centered at (cx, cy). */
    public static void burst(GuiGraphicsExtractor g, int cx, int cy, int size, int rgb, float alpha) {
        sprite(g, COMBINE_FLASH, cx - size / 2, cy - size / 2, size, size, argb(rgb, Mth.clamp(alpha, 0.0F, 0.92F)));
    }

    /** Draws a crisp lightweight segment between two GUI coordinates (for constellation links and beams). */
    public static void line(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, int thickness, int argb) {
        if ((argb >>> 24) == 0) return;
        float dx = x1 - x0;
        float dy = y1 - y0;
        float dist = (float) Math.hypot(dx, dy);
        int steps = Math.max(1, Math.min(80, Math.round(dist / 2.0F)));
        int half = Math.max(0, thickness / 2);
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            int px = Math.round(x0 + dx * t);
            int py = Math.round(y0 + dy * t);
            g.fill(px - half, py - half, px - half + thickness, py - half + thickness, argb);
        }
    }

    /** Draws a dashed segment (used for hover preview links). */
    public static void dashedLine(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, int argb, float phase) {
        if ((argb >>> 24) == 0) return;
        float dx = x1 - x0;
        float dy = y1 - y0;
        float dist = (float) Math.hypot(dx, dy);
        int steps = Math.max(2, Math.min(60, Math.round(dist / 3.0F)));
        for (int i = 0; i <= steps; i++) {
            if (((i + Math.round(phase * 6.0F)) % 3) == 0) continue;
            float t = i / (float) steps;
            int px = Math.round(x0 + dx * t);
            int py = Math.round(y0 + dy * t);
            g.fill(px, py, px + 2, py + 2, argb);
        }
    }

    /** Draws scaled centered text (used for bold +N impact numbers and grade crests). */
    public static void bigCenteredText(GuiGraphicsExtractor g, Font font, Component text, float cx, float cy, float scale, int argb) {
        if ((argb >>> 24) == 0) return;
        int w = font.width(text);
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(scale, scale);
        g.text(font, text, -w / 2, -font.lineHeight / 2, argb);
        g.pose().popMatrix();
    }

    /** Draws centered fitted text cleanly inside a width bound. */
    public static void centered(GuiGraphicsExtractor g, Font font, Component text, int cx, int y, int maxWidth, int argb) {
        var fitted = RpgStyle.fit(font, text, maxWidth);
        g.text(font, fitted, cx - font.width(fitted) / 2, y, argb);
    }

    /** Draws a grade pill badge (e.g. "E등급" / "S등급") tinted with the grade's color palette. */
    public static void gradeBadge(GuiGraphicsExtractor g, Font font, SmithingGrade grade, int x, int y) {
        Component label = Component.translatable("screen.rpgmod.smithing.grade", grade.letter());
        int w = font.width(label) + 10;
        int h = 13;
        g.fill(x, y, x + w, y + h, argb(grade.deep(), 0.92F));
        g.outline(x, y, w, h, argb(grade.primary(), 0.95F));
        g.text(font, label, x + 5, y + 3, argb(grade.highlight(), 1.0F));
    }

    /** Draws the shared attack-change & status caption strip at the bottom of a stage. */
    public static void drawStageCaption(GuiGraphicsExtractor g, SmithingContext ctx, int bgRgb, int borderRgb) {
        SmithingView view = ctx.view();
        int sx = ctx.stageX();
        int sy = ctx.stageY();
        int sw = ctx.stageW();
        int sh = ctx.stageH();
        int barY = sy + sh - 22;
        g.fill(sx + 2, barY, sx + sw - 2, sy + sh - 2, argb(bgRgb, 0.78F));
        g.fill(sx + 2, barY, sx + sw - 2, barY + 1, argb(borderRgb, 0.45F));

        int mid = sx + sw / 2;
        if (ctx.isBreakingThrough()) {
            Component text = Component.translatable("screen.rpgmod.smithing.broke_through");
            centered(g, ctx.font(), text, mid, barY + 3, sw - 12, argb(ctx.displayGrade().highlight(), 1.0F));
            centered(g, ctx.font(), Component.translatable("screen.rpgmod.smithing.skip_hint"), mid, barY + 12, sw - 12, RpgStyle.TEXT_QUIET);
            return;
        }
        if (ctx.isEnhancing()) {
            Component text = Component.translatable("screen.rpgmod.smithing.enhanced");
            centered(g, ctx.font(), text, mid, barY + 3, sw - 12, argb(ctx.displayGrade().highlight(), 1.0F));
            centered(g, ctx.font(), Component.translatable("screen.rpgmod.smithing.skip_hint"), mid, barY + 12, sw - 12, RpgStyle.TEXT_QUIET);
            return;
        }

        Component weaponName = view.weapon().getHoverName();
        centered(g, ctx.font(), weaponName, mid, barY + 2, sw - 14, argb(ctx.grade().highlight(), 1.0F));
        Component sub;
        int subColor;
        if (view.finished()) {
            sub = Component.translatable("screen.rpgmod.smithing.attack", RpgStyle.number(view.attack()));
            subColor = RpgStyle.ACCENT;
        } else if (view.opens().isPresent()) {
            sub = Component.translatable("screen.rpgmod.smithing.opens", view.opens().get());
            subColor = RpgStyle.ENOUGH;
        } else {
            sub = Component.translatable("screen.rpgmod.smithing.attack_change", RpgStyle.number(view.attack()), RpgStyle.number(view.nextAttack()));
            subColor = RpgStyle.TEXT;
        }
        centered(g, ctx.font(), sub, mid, barY + 12, sw - 14, subColor);
    }

    /** Shared clean cost card with theme-specific border and background. */
    public static void themedCostCard(GuiGraphicsExtractor g, SmithingContext ctx, int x, int y, int w, int h,
                                      SmithingView.Cost cost, int bgRgb, int borderRgb) {
        int border = cost.paid() ? borderRgb : 0x7A3832;
        g.fill(x, y, x + w, y + h, argb(bgRgb, 0.88F));
        g.outline(x, y, w, h, argb(border, cost.paid() ? 0.82F : 0.75F));
        RpgStyle.slot(g, x + 2, y + 2, ItemStack.EMPTY);
        RpgStyle.good(g, cost.good(), x + 6, y + 6);
        int room = w - RpgStyle.SLOT - 8;
        g.text(ctx.font(), RpgStyle.fit(ctx.font(), cost.good().name(), room), x + RpgStyle.SLOT + 6, y + 4, RpgStyle.TEXT_QUIET);
        Component amount = Component.literal("%,d / %,d".formatted(cost.good().count(), cost.need()));
        g.text(ctx.font(), RpgStyle.fit(ctx.font(), amount, room), x + RpgStyle.SLOT + 6, y + 14,
                cost.paid() ? RpgStyle.ENOUGH : RpgStyle.LACKING);
    }

    /** Plays a UI sound using an existing vanilla or RpgSounds SoundEvent (never registers new sounds). */
    public static void uiSound(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }
}
