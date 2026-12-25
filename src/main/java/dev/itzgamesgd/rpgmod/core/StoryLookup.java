package dev.itzgamesgd.rpgmod.core;

import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;

/** Where a player is in the story, for features that show it (decision 0057). Published by the quests. */
public interface StoryLookup {
    /** The scene that belongs to what the player is doing now: a file of {@code scenes}, or empty if nobody is to be there. */
    Optional<String> scene(ServerPlayer player);

    /** Who lies in wait for the player now: a file of {@code ambushes}, or empty if nobody does (decision 0067). */
    Optional<String> ambush(ServerPlayer player);

    /** The dungeon in which the player is about to lose: its last room holds whom the story put there (decision 0070). */
    Optional<String> losesIn(ServerPlayer player);

    /** The dungeon to which the player goes back for whom they lost to there: its last room holds that one again (decision 0072). */
    Optional<String> paysBackIn(ServerPlayer player);

    /**
     * @param defence a file of {@code defences}
     * @param night   which of its nights is next, counted from 1
     * @param now     whether that is what the player is doing now
     */
    record Watch(String defence, int night, boolean now) {
    }

    /** The place whose people the player's quest has them stand by, from the quest's first stage to its last (decision 0070). */
    Optional<Watch> watch(ServerPlayer player);

    /** The cart the player is to see safely along a road now: a file of {@code escorts}, or empty (decision 0071). */
    Optional<String> escort(ServerPlayer player);
}
