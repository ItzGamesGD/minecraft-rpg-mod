package dev.itzgamesgd.rpgmod.combat.moves;

/**
 * A mob that loses its footing when its blow is answered. This is all a new mob needs; its blows reach
 * {@link CombatMoves} by themselves, through the game's own damage.
 */
public interface Staggers {
    /**
     * Drops what it is doing and stands open.
     *
     * @param damageTaken what damage to it is multiplied by meanwhile
     */
    void stagger(int ticks, double damageTaken);

    boolean staggered();
}
