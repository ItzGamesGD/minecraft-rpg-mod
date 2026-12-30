package dev.itzgamesgd.rpgmod.client.gear.forge;

import dev.itzgamesgd.rpgmod.client.ui.RpgStyle;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * Custom forged hammer / arcane breakthrough primary button for the Rune Forge screen.
 * Switches smoothly between normal, hover, disabled, and breakthrough artwork without using shared {@code RpgButton}.
 */
public final class ForgeActionButton extends AbstractButton {
    private static final Identifier ENHANCE = RpgIds.id("forge/button_enhance");
    private static final Identifier ENHANCE_HOVER = RpgIds.id("forge/button_enhance_hover");
    private static final Identifier ENHANCE_OFF = RpgIds.id("forge/button_enhance_off");
    private static final Identifier BREAK = RpgIds.id("forge/button_break");
    private static final Identifier BREAK_HOVER = RpgIds.id("forge/button_break_hover");
    private static final float CLICK_VOL = 0.45F;

    /** As it was given: the game greys the message of a button that is off, and its outline with it. */
    private final Component label;
    private final boolean breakthrough;
    private final Runnable onPress;
    private boolean forceHover;
    private float presence = 1.0F;
    private float slideOffsetY;

    public ForgeActionButton(int x, int y, int width, int height, Component label, boolean breakthrough, Runnable onPress) {
        super(x, y, width, height, label);
        this.label = label;
        this.breakthrough = breakthrough;
        this.onPress = onPress;
    }

    public ForgeActionButton enabled(boolean enabled) {
        this.active = enabled;
        return this;
    }

    public void setPresentation(float presence, float slideOffsetY, boolean forceHover) {
        this.presence = Mth.clamp(presence, 0.0F, 1.0F);
        this.slideOffsetY = slideOffsetY;
        this.forceHover = forceHover;
    }

    public boolean isVisuallyHovered() {
        return active && (forceHover || isHoveredOrFocused());
    }

    @Override
    public void playDownSound(SoundManager sounds) {
        sounds.play(SimpleSoundInstance.forUI(RpgSounds.CLICK.event(), breakthrough ? 1.15F : 0.92F, CLICK_VOL));
    }

    @Override
    public void onPress(InputWithModifiers input) {
        onPress.run();
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (presence <= 0.02F) return;
        int drawX = getX();
        int drawY = getY() + Math.round(slideOffsetY);
        int w = getWidth();
        int h = getHeight();
        int alpha = Math.round(presence * 255.0F);
        int tint = ARGB.color(alpha, 0xFF, 0xFF, 0xFF);

        boolean lit = isVisuallyHovered();
        Identifier sprite = !active ? ENHANCE_OFF
                : breakthrough ? (lit ? BREAK_HOVER : BREAK)
                : (lit ? ENHANCE_HOVER : ENHANCE);

        // Soft bloom border halo when hovered & enabled
        if (lit) {
            int halo = ARGB.color(Math.round(presence * 72.0F), breakthrough ? 0xC4 : 0xFF, breakthrough ? 0x7A : 0xB8, breakthrough ? 0xFF : 0x48);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, drawX - 3, drawY - 2, w + 6, h + 4, halo);
        }
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, drawX, drawY, w, h, tint);

        // Centered outlined label nestled below the top crest medallion inside the dark center plate
        Font font = Minecraft.getInstance().font;
        int innerW = Math.max(24, Math.round(w * 0.68F));
        FormattedCharSequence fitted = RpgStyle.fit(font, label, innerW);
        int textX = drawX + (w - font.width(fitted)) / 2;
        int textY = drawY + Math.round(h * 0.56F) - font.lineHeight / 2;
        int textColor = !active ? ARGB.color(alpha, 0x8F, 0x89, 0x98)
                : lit ? ARGB.color(alpha, 0xFF, 0xF7, 0xDC)
                : breakthrough ? ARGB.color(alpha, 0xF0, 0xDC, 0xFF)
                : ARGB.color(alpha, 0xFA, 0xE6, 0xBC);
        int outline = ARGB.color(Math.round(alpha * 0.85F), 0x10, 0x0B, 0x16);

        graphics.text(font, fitted, textX - 1, textY, outline, false);
        graphics.text(font, fitted, textX + 1, textY, outline, false);
        graphics.text(font, fitted, textX, textY - 1, outline, false);
        graphics.text(font, fitted, textX, textY + 1, outline, false);
        graphics.text(font, fitted, textX, textY, textColor, false);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
