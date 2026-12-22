package dev.itzgamesgd.rpgmod.combat.e1;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * The elite's decisions, one call per server tick. Plain Java: it only knows the distance to the player and the
 * patterns, and says which phase the elite is in. {@link EliteActor} turns that into movement and hits.
 *
 * <p>Timing contract (checked by unit tests): a pattern's telegraph is emitted for exactly
 * {@code telegraph_ticks} ticks, and its first active tick, the hit frame, comes right after.
 */
public final class EliteBrain {
    public enum Phase { IDLE, APPROACH, TELEGRAPH, ACTIVE, RECOVERY, STUNNED, GROGGY }

    /** Ticks at the end of a telegraph during which the elite stops turning, so stepping aside works. */
    public static final int FACING_LOCK_TICKS = 3;

    /** What the elite is doing this tick. {@code tick} counts from 0 within the phase. */
    public record Step(Phase phase, E1Config.Pattern pattern, int tick) {
        public boolean started() {
            return tick == 0;
        }

        /** The elite may still turn toward the player. */
        public boolean tracking() {
            return switch (phase) {
                case IDLE, APPROACH -> true;
                case TELEGRAPH -> tick < pattern.telegraphTicks() - FACING_LOCK_TICKS;
                default -> false;
            };
        }
    }

    private final E1Config.Elite elite;
    private final RandomGenerator random;
    private Phase phase = Phase.IDLE;
    private E1Config.Pattern pattern;
    private int tick;
    private int length;

    public EliteBrain(E1Config.Elite elite, RandomGenerator random) {
        this.elite = elite;
        this.random = random;
        this.length = idleLength();
    }

    public Phase phase() {
        return phase;
    }

    /** The pattern being telegraphed, active or recovered from; null when idle, approaching, stunned or groggy. */
    public E1Config.Pattern pattern() {
        return pattern;
    }

    /** Ticks left in the current phase before the next {@link #tick} moves on (0 = this was the last one). */
    public int ticksLeft() {
        return Math.max(0, length - tick);
    }

    /** Advances one tick given the current horizontal distance to the player. */
    public Step tick(double distance) {
        switch (phase) {
            case IDLE -> {
                if (tick >= length) {
                    choose(distance);
                }
            }
            case APPROACH -> {
                E1Config.Pattern fit = pick(distance);
                if (fit != null) {
                    enter(Phase.TELEGRAPH, fit, fit.telegraphTicks());
                }
            }
            case TELEGRAPH -> {
                if (tick >= length) {
                    enter(Phase.ACTIVE, pattern, pattern.activeTicks());
                }
            }
            case ACTIVE -> {
                if (tick >= length) {
                    enter(Phase.RECOVERY, pattern, pattern.recoveryTicks());
                }
            }
            case RECOVERY, STUNNED, GROGGY -> {
                if (tick >= length) {
                    enter(Phase.IDLE, null, idleLength());
                }
            }
        }
        Step step = new Step(phase, pattern, tick);
        tick++;
        return step;
    }

    /** A parried attack stops at once and the elite recovers, keeping that pattern's recovery time. */
    public void parried() {
        if (pattern != null && (phase == Phase.TELEGRAPH || phase == Phase.ACTIVE)) {
            enter(Phase.RECOVERY, pattern, pattern.recoveryTicks());
        }
    }

    /** Cancels whatever the elite was doing and holds it still (counter stun or groggy). */
    public void hold(Phase holdPhase, int ticks) {
        if (holdPhase != Phase.STUNNED && holdPhase != Phase.GROGGY) {
            throw new IllegalArgumentException("hold only STUNNED or GROGGY, not " + holdPhase);
        }
        enter(holdPhase, null, ticks);
    }

    private void choose(double distance) {
        E1Config.Pattern fit = pick(distance);
        if (fit != null) {
            enter(Phase.TELEGRAPH, fit, fit.telegraphTicks());
        } else {
            enter(Phase.APPROACH, null, Integer.MAX_VALUE);
        }
    }

    /** Weighted pick among the patterns whose range contains the distance, or null. */
    E1Config.Pattern pick(double distance) {
        List<E1Config.Pattern> fits = new ArrayList<>();
        int total = 0;
        for (E1Config.Pattern p : elite.patterns()) {
            if (distance >= p.minRange() && distance <= p.maxRange()) {
                fits.add(p);
                total += p.weight();
            }
        }
        if (fits.isEmpty()) {
            return null;
        }
        int roll = random.nextInt(total);
        for (E1Config.Pattern p : fits) {
            roll -= p.weight();
            if (roll < 0) {
                return p;
            }
        }
        return fits.getLast();
    }

    private void enter(Phase next, E1Config.Pattern nextPattern, int nextLength) {
        phase = next;
        pattern = nextPattern;
        length = nextLength;
        tick = 0;
    }

    private int idleLength() {
        int min = elite.idleTicksMin();
        int max = elite.idleTicksMax();
        return max <= min ? min : min + random.nextInt(max - min + 1);
    }
}
