package dev.itzgamesgd.rpgmod.zone.barrier;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Where a barrier's wall stands and where someone past it belongs. Plain Java, over whatever says which columns are closed. */
public final class BarrierGeometry {
    /** The side of a closed column that faces an open one. */
    public static final int NORTH = 1;
    public static final int SOUTH = 2;
    public static final int WEST = 4;
    public static final int EAST = 8;

    /** Whether a column is closed to the player in question. */
    @FunctionalInterface
    public interface Columns {
        boolean closed(int x, int z);
    }

    /** A closed column beside an open one, and which of its sides face open ground. */
    public record Wall(int x, int z, int faces) {
    }

    private BarrierGeometry() {
    }

    /** Every wall column within a square around this one. */
    public static List<Wall> wall(Columns columns, int cx, int cz, int radius) {
        int side = radius * 2 + 3;
        boolean[] closed = new boolean[side * side];
        for (int dz = 0; dz < side; dz++) {
            for (int dx = 0; dx < side; dx++) closed[dz * side + dx] = columns.closed(cx - radius - 1 + dx, cz - radius - 1 + dz);
        }
        List<Wall> wall = new ArrayList<>();
        for (int dz = 1; dz < side - 1; dz++) {
            for (int dx = 1; dx < side - 1; dx++) {
                int at = dz * side + dx;
                if (!closed[at]) continue;
                int faces = (closed[at - side] ? 0 : NORTH) | (closed[at + side] ? 0 : SOUTH) | (closed[at - 1] ? 0 : WEST) | (closed[at + 1] ? 0 : EAST);
                if (faces != 0) wall.add(new Wall(cx - radius - 1 + dx, cz - radius - 1 + dz, faces));
            }
        }
        return wall;
    }

    /**
     * The first open column on the way from here to the middle of the map that has this many more open ones after it, so
     * that someone put there is not at the wall again. Empty if the way is closed all the way.
     */
    public static Optional<int[]> retreat(Columns columns, double x, double z, int clear) {
        double length = Math.hypot(x, z);
        if (length < 1) return Optional.empty();
        int open = 0;
        for (int step = 1; step <= (int) length; step++) {
            int bx = (int) Math.floor(x * (1 - step / length));
            int bz = (int) Math.floor(z * (1 - step / length));
            open = columns.closed(bx, bz) ? 0 : open + 1;
            if (open > clear) return Optional.of(new int[] {bx, bz});
        }
        return Optional.empty();
    }
}
