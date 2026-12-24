package dev.itzgamesgd.rpgmod.combat.moves;

/**
 * A mob that loses its footing when its blow is answered. This is all a new mob needs; its blows reach
 * {@link CombatMoves} by themselves, through the game's own damage.
 */
public interface Staggers {
    /** What the player did. */
    enum Cause { PARRY, COUNTER }

    /**
     * Drops what it is doing and stands open. A boss has a gauge for this instead (decision 0038).
     *
     * @param damageTaken what damage to it is multiplied by meanwhile
     */
    void stagger(Cause cause, int ticks, double damageTaken);

    boolean staggered();
}
