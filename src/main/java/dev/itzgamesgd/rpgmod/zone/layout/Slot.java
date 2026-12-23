package dev.itzgamesgd.rpgmod.zone.layout;

/**
 * A round spot at a position relative to its region, so it moves with the region when the map size changes:
 * {@code along} goes around the region (0 to 1, clockwise from the region's first edge; for the center region, 0 is
 * north) and {@code depth} goes outward (0 at the inner edge or the center, 1 at the outer edge). {@code radius} is in
 * blocks and does not scale. Neither slots nor the ground they change touch a border or each other ({@link RegionLayout} checks). Plain Java.
 */
public sealed interface Slot permits PlaceSlot, Landmark {
    String id();

    String region();

    double along();

    double depth();

    int radius();

    /** Blocks from the middle to where the slot stops changing the ground. No other slot or border may come nearer. */
    default double range() {
        return radius();
    }

    static void check(String what, String id, double along, double depth, int radius) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException(what + " id is missing");
        if (along < 0.0 || along >= 1.0) throw new IllegalArgumentException(what + " " + id + ": along must be in [0, 1)");
        if (depth < 0.0 || depth > 1.0) throw new IllegalArgumentException(what + " " + id + ": depth must be in [0, 1]");
        if (radius < 1) throw new IllegalArgumentException(what + " " + id + ": radius must be at least 1");
    }
}
