package dev.itzgamesgd.rpgmod.zone.layout;

import java.util.Arrays;
import java.util.Locale;

/**
 * Which way the structure on a place is turned (decision 0016). Structures are drawn with north at the top of the plan
 * and their front to the south; {@link #NORTH} leaves them like that and the other three turn the plan's north side to
 * that direction. {@link #TOWARD_CENTER} turns the front to the middle of the map, as nearly as quarter turns can.
 * Plain Java.
 */
public enum Facing {
    NORTH, EAST, SOUTH, WEST, TOWARD_CENTER;

    /** The direction of a structure's front in its plan. */
    private static final double FRONT = 180.0;

    static Facing parse(String place, String text) {
        return Arrays.stream(values()).filter(f -> f.id().equals(text)).findFirst().orElseThrow(() ->
                new IllegalArgumentException("place " + place + ": unknown facing " + text + ", use one of " + Arrays.stream(values()).map(Facing::id).toList()));
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Clockwise quarter turns, 0 to 3, of a structure standing at {@code middle}. */
    int quarterTurns(RegionLayout.Point middle) {
        if (this != TOWARD_CENTER) return ordinal();
        if (Math.hypot(middle.x(), middle.z()) < 1.0) return 0;
        // Halfway between two directions is always decided the same way, whatever the last digit of the angle is.
        double turns = (RegionLayout.angleOf(-middle.x(), -middle.z()) - FRONT) / 90.0;
        return Math.floorMod(Math.round(turns - 1.0E-6), 4);
    }
}
