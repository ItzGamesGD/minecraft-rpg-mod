package dev.itzgamesgd.rpgmod.zone.layout;

import java.util.ArrayList;
import java.util.List;

/**
 * A road over the land (decision 0032), as a line of points {@link #STEP} blocks apart. It runs through the spots the
 * layout names and sways a little between them, so that it does not look drawn with a ruler. Plain Java.
 *
 * @param fights so many blocks along the way somebody waits for a fight, and the land beside the road is level (decision 0104)
 */
public record Trail(String id, double width, List<RegionLayout.Point> way, List<Sign> signs, List<Integer> fights) {
    /** How far the land is level on either side of the road where there is a fight, and it is so for as long a stretch before and after. */
    public static final double ROOM = 9.0;
    /** Blocks between two points of the way. */
    public static final double STEP = 4.0;
    /** The farthest the road strays from the straight line, and the length of one sway. */
    private static final double SWAY = 9.0;
    private static final double SWAY_LENGTH = 110.0;

    /**
     * A signpost beside the road, for whoever comes along it from its start (decision 0034).
     *
     * @param at   blocks along the way
     * @param text the start of its translation keys: {@code <text>.0} and {@code <text>.1} are its two lines
     */
    public record Sign(int at, String text) {
        /** The point of the way it stands at. */
        public int point() {
            return (int) Math.round(at / STEP);
        }
    }

    /** The spot of the road nearest to a column: how far it is, and where along the way, in points. */
    public record Spot(double distance, double along) {
    }

    public Trail {
        way = List.copyOf(way);
        signs = List.copyOf(signs);
        fights = List.copyOf(fights);
        if (way.size() < 2) throw new IllegalArgumentException("trail " + id + " needs at least two spots");
        if (width < 1.0 || width > 16.0) throw new IllegalArgumentException("trail " + id + ": width must be in [1, 16]");
        for (Sign sign : signs) {
            if (sign.point() < 1 || sign.point() >= way.size()) throw new IllegalArgumentException("trail " + id + ": no sign can stand at " + sign.at());
        }
    }

    /** The road through these spots, in order. They are in world directions: a place turned by its facing needs them moved by hand. */
    static Trail through(String id, double width, List<RegionLayout.Point> spots, List<Sign> signs) {
        return through(id, width, spots, signs, List.of());
    }

    static Trail through(String id, double width, List<RegionLayout.Point> spots, List<Sign> signs, List<Integer> fights) {
        if (spots.size() < 2) throw new IllegalArgumentException("trail " + id + " needs at least two spots");
        List<RegionLayout.Point> way = new ArrayList<>();
        for (int i = 0; i + 1 < spots.size(); i++) {
            RegionLayout.Point a = spots.get(i);
            RegionLayout.Point b = spots.get(i + 1);
            double length = Math.hypot(b.x() - a.x(), b.z() - a.z());
            // The same spot twice in a row is once.
            if (length == 0.0) continue;
            int steps = Math.max(1, (int) Math.round(length / STEP));
            // Straight where it leaves and arrives, so that it meets the gates.
            double sway = Math.min(SWAY, length / 14.0);
            double waves = Math.max(1.0, Math.round(length / SWAY_LENGTH));
            for (int s = 0; s < steps; s++) {
                double t = (double) s / steps;
                double off = sway * Math.sin(Math.PI * t) * Math.sin(2.0 * Math.PI * waves * t + i);
                way.add(new RegionLayout.Point(a.x() + (b.x() - a.x()) * t - (b.z() - a.z()) / length * off,
                        a.z() + (b.z() - a.z()) * t + (b.x() - a.x()) / length * off));
            }
        }
        way.add(spots.getLast());
        return new Trail(id, width, way, signs, fights);
    }

    /** How far the land beside the road is level at a spot of the way, in points: round like a clearing where there is a fight, and else 0. */
    public double room(double along) {
        double most = 0;
        for (int fight : fights) {
            double off = Math.abs(along * STEP - fight) / (ROOM + 3);
            if (off < 1) most = Math.max(most, ROOM * Math.sqrt(1 - off * off));
        }
        return most;
    }

    /** The nearest spot of the road, or null if it is farther than {@code within}. */
    public Spot nearest(double x, double z, double within) {
        double best = within;
        double along = -1.0;
        for (int i = 0; i + 1 < way.size(); i++) {
            RegionLayout.Point a = way.get(i);
            RegionLayout.Point b = way.get(i + 1);
            if (Math.abs(a.x() - x) > within + 2 * STEP || Math.abs(a.z() - z) > within + 2 * STEP) continue;
            double dx = b.x() - a.x();
            double dz = b.z() - a.z();
            double t = Math.clamp(((x - a.x()) * dx + (z - a.z()) * dz) / (dx * dx + dz * dz), 0.0, 1.0);
            double distance = Math.hypot(x - a.x() - t * dx, z - a.z() - t * dz);
            if (distance > best) continue;
            best = distance;
            along = i + t;
        }
        return along < 0.0 ? null : new Spot(best, along);
    }

    /** A point beside the road: {@code side} blocks to the right of its direction, or to the left if negative. */
    public RegionLayout.Point beside(int point, double side) {
        RegionLayout.Point a = way.get(Math.max(0, point - 1));
        RegionLayout.Point b = way.get(Math.min(way.size() - 1, point + 1));
        double length = Math.hypot(b.x() - a.x(), b.z() - a.z());
        RegionLayout.Point p = way.get(point);
        return new RegionLayout.Point(p.x() - (b.z() - a.z()) / length * side, p.z() + (b.x() - a.x()) / length * side);
    }
}
