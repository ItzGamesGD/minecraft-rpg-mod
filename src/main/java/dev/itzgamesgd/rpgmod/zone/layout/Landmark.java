package dev.itzgamesgd.rpgmod.zone.layout;

import java.util.List;

/**
 * A big terrain shape at a fixed spot (decision 0014): the volcano, the highest snow peak, the great dune. The layout
 * only says where it is and how wide; its shape is a density function that reads the distance to it. {@code lake} is
 * null when nothing is filled in; {@code flows} and {@code vents} are empty for all but volcanoes. Plain Java.
 */
public record Landmark(String id, String region, double along, double depth, int radius, Lake lake,
                       List<LavaFlow> flows, List<Vent> vents) implements Slot {
    /**
     * A round pool in the middle of a landmark: every column within {@code radius} whose ground is lower than
     * {@code level} is filled with {@code block} up to (not including) that height.
     */
    public record Lake(String block, int radius, int level) {
    }

    /** A smoking hole, {@code at} radii from the middle in the direction of {@code angle}. */
    public record Vent(double angle, double at) {
    }

    /** The flow whose edge is nearest to a point seen from the middle, or null without flows. */
    public LavaFlow nearestFlow(double dx, double dz) {
        LavaFlow nearest = null;
        double least = Double.POSITIVE_INFINITY;
        for (LavaFlow flow : flows) {
            double distance = flow.distance(dx, dz, radius);
            if (distance >= least) continue;
            least = distance;
            nearest = flow;
        }
        return nearest;
    }

    public Landmark {
        flows = List.copyOf(flows);
        vents = List.copyOf(vents);
        Slot.check("landmark", id, along, depth, radius);
        if (lake != null && (lake.radius() < 1 || lake.radius() >= radius)) {
            throw new IllegalArgumentException("landmark " + id + ": lake radius must be from 1 to below the landmark radius");
        }
    }
}
