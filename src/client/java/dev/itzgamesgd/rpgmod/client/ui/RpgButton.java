package dev.itzgamesgd.rpgmod.client.ui;

import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The buttons mod screens use. {@link #primary}: the one thing the screen is for, with a centered label.
 * {@link #card}: one choice in a list, label on the left and a short note on the right; the chosen one is highlighted.
 */
public final class RpgButton extends AbstractButton {
    private static final int PADDING = 7;
    /** As quiet as the game's own. */
    private static final float CLICK = 0.4F;

    private final boolean card;
    private final Component note;
    private final boolean selected;
    private final Runnable onPress;

    private RpgButton(int x, int y, int width, int height, Component label, Component note, boolean card, boolean selected,
                      Runnable onPress) {
        super(x, y, width, height, label);
        this.card = card;
        this.note = note;
        this.selected = selected;
        this.onPress = onPress;
    }

    public static RpgButton primary(int x, int y, int width, int height, Component label, Runnable onPress) {
        return new RpgButton(x, y, width, height, label, CommonComponents.EMPTY, false, true, onPress);
    }

    /** The way back, next to a primary button. */
    public static RpgButton plain(int x, int y, int width, int height, Component label, Runnable onPress) {
        return new RpgButton(x, y, width, height, label, CommonComponents.EMPTY, false, false, onPress);
    }

    public static RpgButton card(int x, int y, int width, int height, Component label, Component note, boolean selected,
                                 Runnable onPress) {
        return new RpgButton(x, y, width, height, label, note, true, selected, onPress);
    }

    /** Off means it is drawn quietly and cannot be pressed. */
    public RpgButton enabled(boolean enabled) {
        active = enabled;
        return this;
    }

    @Override
    public void playDownSound(SoundManager sounds) {
        sounds.play(SimpleSoundInstance.forUI(RpgSounds.CLICK.event(), 1, CLICK));
    }

    @Override
    public void onPress(InputWithModifiers input) {
        onPress.run();
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        Font font = Minecraft.getInstance().font;
        boolean lit = active && isHoveredOrFocused();
        String sprite = !active ? "button_off" : (selected ? "button_main" : "button") + (lit ? "_hover" : "");
        RpgStyle.sprite(graphics, sprite, getX(), getY(), getWidth(), getHeight());
        int color = active ? RpgStyle.TEXT : RpgStyle.TEXT_QUIET;
        int textY = getY() + (getHeight() - font.lineHeight) / 2 + 1;
        int inner = getWidth() - 2 * PADDING;
        if (!card) {
            // A small button has little room to give away.
            FormattedCharSequence label = RpgStyle.fit(font, getMessage(), getWidth() - 2 * Math.min(PADDING, getWidth() / 8));
            graphics.text(font, label, getX() + (getWidth() - font.width(label)) / 2, textY, color);
            return;
        }
        FormattedCharSequence right = RpgStyle.fit(font, note, inner / 2);
        int rightWidth = font.width(right);
        int labelWidth = inner - (rightWidth == 0 ? 0 : rightWidth + PADDING);
        graphics.text(font, RpgStyle.fit(font, getMessage(), labelWidth), getX() + PADDING, textY, color);
        graphics.text(font, right, getX() + getWidth() - PADDING - rightWidth, textY, RpgStyle.TEXT_QUIET);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
