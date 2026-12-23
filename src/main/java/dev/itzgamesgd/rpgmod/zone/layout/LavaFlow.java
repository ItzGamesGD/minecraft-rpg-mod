package dev.itzgamesgd.rpgmod.zone.layout;

/**
 * A stream down a landmark's side (decision 0015): lava, or an old flow that has cooled. It leaves the landmark's
 * middle at {@code angle} degrees (0 north, clockwise), runs from {@code from} to {@code to} radii out and swings up to
 * {@code bend} degrees to either side on the way. {@code width} is half its breadth in blocks halfway down; it widens
 * as it goes. {@code block} fills it. Plain Java.
 */
public record LavaFlow(String id, String block, double angle, double from, double to, double width, double bend) {
    public LavaFlow {
        if (from < 0.0 || to <= from || to > 1.0) throw new IllegalArgumentException("flow " + id + ": must run from 0 to 1 radii, outward");
        if (width <= 0.0) throw new IllegalArgumentException("flow " + id + ": width must be positive");
    }

    /** How far down the flow a point is: 0 at its source, 1 at its tip, beyond that outside. */
    public double progress(double dx, double dz, double radius) {
        return (Math.hypot(dx, dz) / radius - from) / (to - from);
    }

    /** The angle of the middle of the flow, {@code d} radii out. */
    public double angleAt(double d) {
        return angle + bend * (0.65 * Math.sin(d * 11.0 + angle) + 0.35 * Math.sin(d * 27.0 + angle * 2.3));
    }

    /** Blocks from a point, seen from the landmark's middle, to the edge of the flow. Negative inside it. */
    public double distance(double dx, double dz, double radius) {
        double r = Math.hypot(dx, dz);
        double d = r / radius;
        double held = Math.clamp(d, from, to);
        double off = Math.toRadians(Math.IEEEremainder(RegionLayout.angleOf(dx, dz) - angleAt(held), 360.0));
        // A flow that swings sideways is crossed at a slant, so it is nearer than along the circle.
        double slant = Math.toRadians(angleAt(held + 0.01) - angleAt(held - 0.01)) / 0.02 * held;
        double across = Math.abs(off) * r / Math.sqrt(1.0 + slant * slant);
        double half = width * (0.6 + 0.8 * (held - from) / (to - from));
        return Math.hypot(across, (d - held) * radius) - half;
    }
}
