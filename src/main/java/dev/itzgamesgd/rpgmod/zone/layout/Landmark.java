package dev.itzgamesgd.rpgmod.zone.layout;

/**
 * A big terrain shape at a fixed spot (decision 0014): the volcano, the highest snow peak, the great dune. The layout
 * only says where it is and how wide; its shape is a density function that reads the distance to it. {@code lake} is
 * null when nothing is filled in. Plain Java.
 */
public record Landmark(String id, String region, double along, double depth, int radius, Lake lake) implements Slot {
    /**
     * A round pool in the middle of a landmark: every column within {@code radius} whose ground is lower than
     * {@code level} is filled with {@code block} up to (not including) that height.
     */
    public record Lake(String block, int radius, int level) {
    }

    public Landmark {
        Slot.check("landmark", id, along, depth, radius);
        if (lake != null && (lake.radius() < 1 || lake.radius() >= radius)) {
            throw new IllegalArgumentException("landmark " + id + ": lake radius must be from 1 to below the landmark radius");
        }
    }
}
