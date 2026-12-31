package dev.itzgamesgd.rpgmod.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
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
    private static final int MOUSE_WIDTH = 7;
    private static final List<Integer> MOUSE = List.of(InputConstants.MOUSE_BUTTON_LEFT, InputConstants.MOUSE_BUTTON_MIDDLE, InputConstants.MOUSE_BUTTON_RIGHT);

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

    /** What has to be pressed together. A button of the mouse is drawn as one, for its name is far too long. */
    public static void keys(GuiGraphicsExtractor graphics, Font font, List<KeyMapping> keys, int x, int y) {
        plate(graphics, font, keys, x + (SIZE - width(font, keys)) / 2, y + HEIGHT - KEY_HEIGHT);
    }

    /** How wide the plate of these is. */
    public static int width(Font font, List<KeyMapping> keys) {
        return Math.max(KEY_HEIGHT, wide(font, keys, keys.stream().map(KeyMappingHelper::getBoundKeyOf).toList()) + 6);
    }

    private static int wide(Font font, List<KeyMapping> keys, List<InputConstants.Key> bound) {
        int wide = 0;
        for (int i = 0; i < bound.size(); i++) wide += (i > 0 ? 2 : 0) + (mouse(bound.get(i)) ? MOUSE_WIDTH : font.width(keys.get(i).getTranslatedKeyMessage()) - 1);
        return wide;
    }

    /** Only the plate, from this corner on. */
    public static void plate(GuiGraphicsExtractor graphics, Font font, List<KeyMapping> keys, int left, int top) {
        List<InputConstants.Key> bound = keys.stream().map(KeyMappingHelper::getBoundKeyOf).toList();
        int wide = wide(font, keys, bound);
        int width = Math.max(KEY_HEIGHT, wide + 6);
        RpgStyle.sprite(graphics, "key", left, top, width, KEY_HEIGHT);
        int at = left + (width - wide) / 2;
        for (int i = 0; i < bound.size(); i++) {
            if (mouse(bound.get(i))) {
                mouse(graphics, bound.get(i).getValue(), at, top + 1);
                at += MOUSE_WIDTH + 2;
            } else {
                Component name = keys.get(i).getTranslatedKeyMessage();
                graphics.text(font, name, at, top + 2, RpgStyle.TEXT);
                at += font.width(name) + 1;
            }
        }
    }

    private static boolean mouse(InputConstants.Key key) {
        return key.getType() == InputConstants.Type.MOUSE && MOUSE.contains(key.getValue());
    }

    /** A mouse of 7 x 8 whose button is lit. */
    private static void mouse(GuiGraphicsExtractor graphics, int button, int x, int y) {
        int line = RpgStyle.TEXT;
        graphics.fill(x + 1, y, x + 6, y + 1, line);
        graphics.fill(x + 1, y + 7, x + 6, y + 8, line);
        graphics.fill(x, y + 1, x + 1, y + 7, line);
        graphics.fill(x + 6, y + 1, x + 7, y + 7, line);
        graphics.fill(x + 1, y + 4, x + 6, y + 5, line);
        if (button == InputConstants.MOUSE_BUTTON_MIDDLE) graphics.fill(x + 3, y + 1, x + 4, y + 3, RpgStyle.ACCENT);
        else {
            graphics.fill(x + 3, y + 1, x + 4, y + 4, line);
            int from = button == InputConstants.MOUSE_BUTTON_RIGHT ? x + 4 : x + 1;
            graphics.fill(from, y + 1, from + 2, y + 4, RpgStyle.ACCENT);
        }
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
