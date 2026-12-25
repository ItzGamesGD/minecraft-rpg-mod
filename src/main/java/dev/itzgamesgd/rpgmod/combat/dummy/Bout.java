package dev.itzgamesgd.rpgmod.combat.dummy;

/** What one player has dealt to straw men without a longer pause. */
final class Bout {
    /** So many ticks without a blow, and the next one begins a new bout. */
    static final int PAUSE = 80;

    private double total;
    private int blows;
    private int first;
    private int last;

    /** @param now in ticks */
    void add(double damage, int now) {
        if (blows == 0 || now - last > PAUSE) {
            total = 0;
            blows = 0;
            first = now;
        }
        total += damage;
        blows++;
        last = now;
    }

    double total() {
        return total;
    }

    int blows() {
        return blows;
    }

    /** Damage a second. The first blow counts as having taken a second too, or it would be worth anything. */
    double perSecond() {
        return total / Math.max(1, (last - first) / 20.0);
    }
}
