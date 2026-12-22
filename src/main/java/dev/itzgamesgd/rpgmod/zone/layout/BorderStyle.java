package dev.itzgamesgd.rpgmod.zone.layout;

import java.util.Locale;

/**
 * How one kind of border between regions is drawn in the world. {@code size} is the ridge height above the ground,
 * or the river depth below sea level. Plain Java.
 */
public record BorderStyle(Kind kind, int halfWidth, int size) {
    public enum Kind {
        /** A raised stone ridge, highest on the border line. */
        RIDGE,
        /** A water channel cut down below sea level. */
        RIVER,
        /** Nothing is drawn; only the biomes change. */
        NONE;

        static Kind parse(String text) {
            try {
                return valueOf(text.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("unknown border kind '" + text + "' (ridge, river or none)");
            }
        }
    }

    public BorderStyle {
        if (kind != Kind.NONE && halfWidth < 1) throw new IllegalArgumentException("border half_width must be at least 1");
        if (kind != Kind.NONE && size < 1) throw new IllegalArgumentException("border size must be at least 1");
    }

    /** How strongly the border shapes the ground at {@code distance} blocks from its line: 1 on the line, 0 at the edge. */
    public double weight(double distance) {
        if (kind == Kind.NONE || distance >= halfWidth) return 0.0;
        double t = distance / halfWidth;
        return 0.5 * (1.0 + Math.cos(Math.PI * t));
    }
}
