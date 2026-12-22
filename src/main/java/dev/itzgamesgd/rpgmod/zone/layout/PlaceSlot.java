package dev.itzgamesgd.rpgmod.zone.layout;

/**
 * A spot reserved inside a region for a hand-made place (town, resonance tower, boss ground, or a slot kept open for
 * later), so places added later never land on player builds. The position is relative to the region, so it stays
 * inside the region whatever size the map is: {@code along} goes around the region (0 to 1, clockwise from the
 * region's first edge; for the center region, 0 is north) and {@code depth} goes outward (0 at the inner edge or
 * the center, 1 at the outer edge). {@code radius} is in blocks and does not scale. Plain Java.
 */
public record PlaceSlot(String id, String region, String kind, double along, double depth, int radius) {
    public PlaceSlot {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("place id is missing");
        if (along < 0.0 || along >= 1.0) throw new IllegalArgumentException("place " + id + ": along must be in [0, 1)");
        if (depth < 0.0 || depth > 1.0) throw new IllegalArgumentException("place " + id + ": depth must be in [0, 1]");
        if (radius < 1) throw new IllegalArgumentException("place " + id + ": radius must be at least 1");
    }
}
