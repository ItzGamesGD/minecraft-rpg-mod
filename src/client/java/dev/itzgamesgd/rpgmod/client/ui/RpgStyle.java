package dev.itzgamesgd.rpgmod.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.locale.Language;
import net.minecraft.util.FormattedCharSequence;

/** Colors and small drawing helpers every mod screen shares. Flat colors only: no textures until there is final art. */
public final class RpgStyle {
    public static final int PANEL = 0xF0151A22;
    public static final int PANEL_EDGE = 0xFF4A5568;
    public static final int INSET = 0xFF1F2632;
    public static final int INSET_HOVER = 0xFF2A3342;
    public static final int LINE = 0xFF313B4A;
    public static final int ACCENT = 0xFFE0A93B;
    public static final int ACCENT_FILL = 0xFF4A3A1A;
    public static final int ACCENT_FILL_HOVER = 0xFF614C22;
    public static final int TEXT = 0xFFF2F2F2;
    public static final int TEXT_QUIET = 0xFFA3AEBD;

    private static final String ELLIPSIS = "…";

    private RpgStyle() {
    }

    /** A filled box with a one-pixel edge. */
    public static void box(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int fill, int edge) {
        graphics.fill(x, y, x + width, y + height, fill);
        graphics.outline(x, y, width, height, edge);
    }

    /** The text, cut with an ellipsis if it is wider than {@code width}, so no language runs over its box. */
    public static FormattedCharSequence fit(Font font, Component text, int width) {
        if (font.width(text) <= width) return text.getVisualOrderText();
        FormattedText cut = font.substrByWidth(text, Math.max(0, width - font.width(ELLIPSIS)));
        return Language.getInstance().getVisualOrder(FormattedText.composite(cut, FormattedText.of(ELLIPSIS)));
    }
}
