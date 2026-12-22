package dev.itzgamesgd.rpgmod.combat.e1;

/**
 * A read-only view of one running E1 session, for automated play tests (the play loop's bot). Reading it changes
 * nothing in the run.
 *
 * @param phase         the elite's {@link EliteBrain.Phase} name
 * @param pattern       the pattern id while telegraphing, active or recovering, otherwise empty
 * @param phaseTicksLeft ticks left in that phase (0 = the next tick starts the next phase)
 * @param distance      horizontal distance from the player to the elite, in blocks
 * @param gliding       the player is in the middle of a dodge or dash movement
 * @param skillsReady   bit {@code i} is set when skill {@code i} is off cooldown
 * @param fightTicks    ticks since the countdown ended (0 before)
 * @param eliteHealth   the elite's health from 0 to 1
 */
public record E1Snapshot(String style, int run, boolean fighting, String phase, String pattern, int phaseTicksLeft,
        double eliteX, double eliteZ, double distance, boolean gliding, boolean skillPending, boolean counterOpen,
        boolean dodgeReady, boolean parryReady, int skillsReady, int fightTicks, float eliteHealth) {
    public boolean skillReady(int index) {
        return (skillsReady & (1 << index)) != 0;
    }
}
