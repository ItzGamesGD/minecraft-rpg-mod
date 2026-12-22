package dev.itzgamesgd.rpgmod.core;

import java.util.Locale;
import java.util.Optional;

/**
 * Combat key presses the client sends to the server.
 *
 * <p>Experiment E1 sends them as an ordinary command, {@code /rpgmod input <action> [forward] [strafe]}, so the
 * gray box needs no custom network packets. The client builds the command with {@link #command}; the combat
 * feature parses it with {@link #parse}.
 */
public enum CombatInput {
    DODGE,
    PARRY,
    SKILL_1,
    SKILL_2,
    SKILL_3;

    public static final String ROOT = "rpgmod";
    public static final String LITERAL = "input";

    /** Lower-case id used in the command, for example {@code skill_1}. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * Command text without the leading slash. {@code forward} and {@code strafe} are -1, 0 or 1 (strafe 1 = right)
     * and only matter for {@link #DODGE}.
     */
    public String command(int forward, int strafe) {
        return ROOT + " " + LITERAL + " " + id() + " " + clamp(forward) + " " + clamp(strafe);
    }

    public static Optional<CombatInput> parse(String id) {
        for (CombatInput input : values()) {
            if (input.id().equals(id)) {
                return Optional.of(input);
            }
        }
        return Optional.empty();
    }

    public static int clamp(int axis) {
        return Integer.signum(axis);
    }
}
