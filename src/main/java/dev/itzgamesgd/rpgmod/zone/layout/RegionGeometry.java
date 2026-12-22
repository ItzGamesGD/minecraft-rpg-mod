package dev.itzgamesgd.rpgmod.zone.layout;

import java.util.List;

/**
 * Just the shape of a {@link RegionLayout}: the center circle, the ring sectors and the map edge. Terrain uses it to
 * fade one region's ground into the next, so the ground never breaks at a border. Plain Java.
 */
public record RegionGeometry(double radius, double centerRadius, double startAngle, String center, List<String> ring) {
    public RegionGeometry {
        ring = List.copyOf(ring);
    }

    /** Region ids in the order {@link #weights} uses: the center first, then the ring clockwise. */
    public String regionAt(int index) {
        return index == 0 ? center : ring.get(index - 1);
    }

    public int regionCount() {
        return ring.size() + 1;
    }

    /**
     * How much each region shapes the ground at a column; the weights add up to 1. A column further than {@code width}
     * from every border line belongs to one region alone. Beyond the map edge the nearest region carries on.
     */
    public void weights(double x, double z, double width, float[] out) {
        double r = Math.hypot(x, z);
        double angle = RegionLayout.angleOf(x, z);
        double sector = 360.0 / ring.size();
        double sum = 0.0;
        for (int i = 0; i < out.length; i++) {
            double inset;
            if (i == 0) {
                inset = centerRadius - r;
            } else {
                double middle = startAngle + (i - 0.5) * sector;
                double off = Math.abs(RegionLayout.normalize(angle - middle + 180.0) - 180.0);
                double toLine = sector / 2.0 - off;
                double lineDistance = r * Math.sin(Math.toRadians(Math.min(Math.abs(toLine), 90.0)));
                inset = Math.min(r - centerRadius, toLine < 0 ? -lineDistance : lineDistance);
            }
            double w = smooth((inset + width) / (2.0 * width));
            out[i] = (float) w;
            sum += w;
        }
        for (int i = 0; i < out.length; i++) out[i] = (float) (out[i] / sum);
    }

    /** 1 inside the map, falling to 0 over {@code width} blocks beyond the edge. */
    public double insideWeight(double x, double z, double width) {
        return 1.0 - smooth((Math.hypot(x, z) - radius) / width);
    }

    /** Distance in blocks from a column to the nearest border line of one kind. */
    public double borderDistance(Border border, double x, double z) {
        double r = Math.hypot(x, z);
        return switch (border) {
            case CENTER -> Math.abs(r - centerRadius);
            case EDGE -> Math.abs(r - radius);
            case RING -> {
                double sector = 360.0 / ring.size();
                double into = RegionLayout.normalize(RegionLayout.angleOf(x, z) - startAngle) % sector;
                yield r * Math.sin(Math.toRadians(Math.min(Math.min(into, sector - into), 90.0)));
            }
        };
    }

    private static double smooth(double t) {
        double c = Math.max(0.0, Math.min(1.0, t));
        return c * c * (3.0 - 2.0 * c);
    }
}
