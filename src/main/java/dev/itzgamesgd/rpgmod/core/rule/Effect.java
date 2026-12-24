package dev.itzgamesgd.rpgmod.core.rule;

import java.util.function.Consumer;

/** Makes one thing happen for a player. Read from JSON by {@link Rules}. */
@FunctionalInterface
public interface Effect {
    void apply(RuleContext ctx);

    /** Reports ids that lead nowhere. Runs when every content folder has been read. */
    default void check(Consumer<String> problem) {
    }
}
