package dev.itzgamesgd.rpgmod.combat.moves;

/**
 * One player's dodge, parry and counter over time, and what they do to a blow. Plain Java. Taken from experiment E1's
 * {@code DefenseState} (PR #7), with both answers open to everyone.
 *
 * <p>Times are server ticks. A press at tick {@code p} covers {@code p .. p + window - 1}.
 *
 * <pre>
 * ready --dodge--> sliding (unhurt) --blow--> counter open --next hit--> ready
 * ready --parry--> guard up --blow--> attacker staggers, ready again
 *                           --no blow--> cooling down --> ready
 * </pre>
 */
public final class MoveState {
    public enum Outcome { HIT, DODGED, PARRIED }

    private static final int NEVER = Integer.MIN_VALUE / 2;

    private int slidingUntil = NEVER;
    private int dodgeReadyAt = NEVER;
    private int guardUntil = NEVER;
    private int parryReadyAt = NEVER;
    private int counterUntil = NEVER;

    /** Starts a dodge unless the last one is still cooling down. It lowers the guard: one answer at a time. */
    public boolean dodge(MoveRules rules, int now) {
        if (now < dodgeReadyAt) return false;
        slidingUntil = now + rules.dodge().invulnerableTicks();
        dodgeReadyAt = now + rules.dodge().cooldownTicks();
        guardUntil = NEVER;
        return true;
    }

    /** Raises the guard unless the last miss is still cooling down, or during a dodge. */
    public boolean parry(MoveRules rules, int now) {
        if (now < parryReadyAt || sliding(now)) return false;
        guardUntil = now + rules.parry().windowTicks();
        parryReadyAt = guardUntil + rules.parry().missCooldownTicks();
        return true;
    }

    /** Decides a blow that arrives now. {@code parryable} is false for what no guard can turn aside. */
    public Outcome blow(MoveRules rules, int now, boolean parryable) {
        if (sliding(now)) {
            counterUntil = now + rules.counter().windowTicks();
            return Outcome.DODGED;
        }
        if (parryable && now < guardUntil) {
            guardUntil = NEVER;
            // Only a miss has to be waited out.
            parryReadyAt = now + 1;
            return Outcome.PARRIED;
        }
        return Outcome.HIT;
    }

    /** During the part of a dodge in which nothing hurts. */
    public boolean sliding(int now) {
        return now < slidingUntil;
    }

    public boolean counterOpen(int now) {
        return now < counterUntil;
    }

    /** Uses the counter up. */
    public void counterUsed() {
        counterUntil = NEVER;
    }
}
