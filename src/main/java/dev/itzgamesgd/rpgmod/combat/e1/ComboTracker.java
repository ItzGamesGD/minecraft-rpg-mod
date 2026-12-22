package dev.itzgamesgd.rpgmod.combat.e1;

/** Counts the basic attack chain: 1, 2, 3, then back to 1. Plain Java. */
public final class ComboTracker {
    private static final int NEVER = Integer.MIN_VALUE / 2;

    private final int hits;
    private final int minIntervalTicks;
    private final int resetAfterTicks;
    private int lastTick = NEVER;
    private int index = -1;

    public ComboTracker(E1Config.Combo combo) {
        this(combo.hits().size(), combo.minIntervalTicks(), combo.resetAfterTicks());
    }

    ComboTracker(int hits, int minIntervalTicks, int resetAfterTicks) {
        this.hits = hits;
        this.minIntervalTicks = minIntervalTicks;
        this.resetAfterTicks = resetAfterTicks;
    }

    /**
     * A basic attack press at {@code now}. Returns the 0-based hit in the chain, or -1 when the press came
     * sooner than the minimum interval and is ignored.
     */
    public int press(int now) {
        int since = now - lastTick;
        if (since < minIntervalTicks) {
            return -1;
        }
        if (since > resetAfterTicks || index + 1 >= hits) {
            index = 0;
        } else {
            index++;
        }
        lastTick = now;
        return index;
    }

    /** Starts the chain over, for example after a skill. */
    public void reset() {
        index = -1;
    }
}
