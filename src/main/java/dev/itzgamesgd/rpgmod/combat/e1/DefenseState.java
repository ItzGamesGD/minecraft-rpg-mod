package dev.itzgamesgd.rpgmod.combat.e1;

/**
 * The player's dodge and parry timing, and what happens when an elite attack reaches them. Plain Java.
 *
 * <p>Ticks are server ticks. A press at tick {@code p} covers ticks {@code p .. p + window - 1}.
 */
public final class DefenseState {
    public enum Outcome { HIT, DODGED, PERFECT_DODGE, PARRIED }

    private static final int NEVER = Integer.MIN_VALUE / 2;

    private final E1Config.Dodge dodge;
    private final E1Config.Style style;
    private int dodgeTick = NEVER;
    private int dodgeReadyTick = NEVER;
    private int parryTick = NEVER;
    private int parryReadyTick = NEVER;
    private int counterUntilTick = NEVER;

    public DefenseState(E1Config.Dodge dodge, E1Config.Style style) {
        this.dodge = dodge;
        this.style = style;
    }

    /** Starts a dodge unless it is still cooling down. */
    public boolean tryDodge(int now) {
        if (now < dodgeReadyTick) {
            return false;
        }
        dodgeTick = now;
        dodgeReadyTick = now + dodge.cooldownTicks();
        return true;
    }

    /** Raises a parry, only in the parry style and only when the last miss has cooled down. */
    public boolean tryParry(int now) {
        if (style.defense() != E1Config.Defense.PARRY || now < parryReadyTick) {
            return false;
        }
        E1Config.Parry parry = style.parry();
        parryTick = now;
        parryReadyTick = now + parry.windowTicks() + parry.missCooldownTicks();
        return true;
    }

    public boolean invulnerable(int now) {
        return now - dodgeTick < dodge.invulnerableTicks();
    }

    public boolean dodgeReady(int now) {
        return now >= dodgeReadyTick;
    }

    public boolean parryReady(int now) {
        return style.defense() == E1Config.Defense.PARRY && now >= parryReadyTick;
    }

    /** Decides an elite attack that reached the player at {@code now}. */
    public Outcome resolve(int now, boolean parryable) {
        if (invulnerable(now)) {
            if (style.defense() == E1Config.Defense.DODGE_COUNTER
                    && now - dodgeTick < style.perfectDodge().windowTicks()) {
                counterUntilTick = now + style.counter().windowTicks();
                return Outcome.PERFECT_DODGE;
            }
            return Outcome.DODGED;
        }
        if (style.defense() == E1Config.Defense.PARRY && parryable
                && now - parryTick < style.parry().windowTicks()) {
            parryTick = NEVER;
            parryReadyTick = now + 1; // a successful parry has no miss cooldown
            return Outcome.PARRIED;
        }
        return Outcome.HIT;
    }

    public boolean counterOpen(int now) {
        return now < counterUntilTick;
    }

    /** Uses up the counter window: true when the next basic attack should be a counter strike. */
    public boolean consumeCounter(int now) {
        if (!counterOpen(now)) {
            return false;
        }
        counterUntilTick = NEVER;
        return true;
    }
}
