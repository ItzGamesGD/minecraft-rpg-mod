package dev.itzgamesgd.rpgmod.core.rule;

import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

/** Answers one yes-or-no question about a player. Read from JSON by {@link Rules}. */
@FunctionalInterface
public interface Condition {
    boolean test(ServerPlayer player);

    /** Reports ids that lead nowhere. Runs when every content folder has been read. */
    default void check(Consumer<String> problem) {
    }
}
