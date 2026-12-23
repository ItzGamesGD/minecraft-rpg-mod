package dev.itzgamesgd.rpgmod.zone.layout;

import java.util.Arrays;

/** Finds the height a place is levelled to when nobody wrote one down (decision 0016). Plain Java. */
public final class SlotGround {
    /** Samples from the middle of the circle to its rim. */
    private static final int STEPS = 10;

    /** The height of the natural ground at a column. */
    @FunctionalInterface
    public interface HeightAt {
        float at(int blockX, int blockZ);
    }

    private SlotGround() {
    }

    /**
     * The median height of the ground inside a circle, as a whole block: half of the circle is dug away and half filled
     * up, and a lone peak or pit does not count for much. The same ground always gives the same height.
     */
    public static int median(HeightAt ground, double x, double z, double radius) {
        float[] heights = new float[(2 * STEPS + 1) * (2 * STEPS + 1)];
        int n = 0;
        for (int i = -STEPS; i <= STEPS; i++) {
            for (int j = -STEPS; j <= STEPS; j++) {
                if (i * i + j * j > STEPS * STEPS) continue;
                heights[n++] = ground.at((int) Math.floor(x + i * radius / STEPS), (int) Math.floor(z + j * radius / STEPS));
            }
        }
        Arrays.sort(heights, 0, n);
        // The circle always holds an odd number of samples.
        return Math.round(heights[n / 2]);
    }
}
