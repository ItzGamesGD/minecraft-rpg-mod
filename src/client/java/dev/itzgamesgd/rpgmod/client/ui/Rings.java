package dev.itzgamesgd.rpgmod.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The round frames at the bottom of the screen, 30 wide with a picture of 16 in the middle, and the key below each. */
public final class Rings {
    public static final int SIZE = 30;
    /** With the key, which covers the lowest part of the ring. */
    public static final int HEIGHT = 37;
    /** The field within the frame, and the frame's gold. */
    public static final double FIELD = 11.6;
    public static final double RIM = 14.1;
    private static final int KEY_HEIGHT = 11;

    private Rings() {
    }

    /** The key's name, as wide as it needs to be. */
    public static void key(GuiGraphicsExtractor graphics, Font font, Component key, int x, int y) {
        int width = Math.max(KEY_HEIGHT, font.width(key) + 5);
        int left = x + (SIZE - width) / 2;
        int top = y + HEIGHT - KEY_HEIGHT;
        RpgStyle.sprite(graphics, "key", left, top, width, KEY_HEIGHT);
        graphics.text(font, key, left + (width - font.width(key) + 1) / 2, top + 2, RpgStyle.TEXT);
    }

    /**
     * Part of a round band about the middle of the ring at x, y.
     *
     * @param from where it begins, clockwise from the top; a whole turn is 1
     */
    public static void band(GuiGraphicsExtractor graphics, int x, int y, double inner, double outer, double from, double to, int color) {
        for (int row = 0; row < SIZE; row++) {
            int start = -1;
            for (int column = 0; column <= SIZE; column++) {
                boolean in = column < SIZE && within(column + 0.5 - SIZE / 2.0, row + 0.5 - SIZE / 2.0, inner, outer, from, to);
                if (in && start < 0) start = column;
                if (!in && start >= 0) {
                    graphics.fill(x + start, y + row, x + column, y + row + 1, color);
                    start = -1;
                }
            }
        }
    }

    static boolean within(double dx, double dy, double inner, double outer, double from, double to) {
        double away = Math.hypot(dx, dy);
        if (away < inner || away > outer) return false;
        double turn = Math.atan2(dx, -dy) / (2 * Math.PI);
        if (turn < 0) turn++;
        return turn >= from && turn < to;
    }
}
