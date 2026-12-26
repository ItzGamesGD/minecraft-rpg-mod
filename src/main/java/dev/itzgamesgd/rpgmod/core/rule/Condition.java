package dev.itzgamesgd.rpgmod.core.rule;

import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

/** Answers one yes-or-no question about a player. Read from JSON by {@link Rules}. */
@FunctionalInterface
public interface Condition {
    boolean test(ServerPlayer player);

    /** Makes it true as if the player had seen to it, for whoever goes straight to a later part of the story (decision 0080). Not every condition can. */
    default void fulfil(ServerPlayer player) {
    }

    /** Reports ids that lead nowhere. Runs when every content folder has been read. */
    default void check(Consumer<String> problem) {
    }
}
