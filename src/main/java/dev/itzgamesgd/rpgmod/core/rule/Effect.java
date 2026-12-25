package dev.itzgamesgd.rpgmod.core.rule;

import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;

/** Makes one thing happen for a player. Read from JSON by {@link Rules}. */
@FunctionalInterface
public interface Effect {
    void apply(RuleContext ctx);

    /** What it surely gives, to be read before it is carried out. Empty for one that gives nothing one can name, or only by chance. */
    default Optional<Component> describe() {
        return Optional.empty();
    }

    /** Reports ids that lead nowhere. Runs when every content folder has been read. */
    default void check(Consumer<String> problem) {
    }
}
