package dev.itzgamesgd.rpgmod.core;

import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;

/** Where a player is in the story, for features that show it (decision 0057). Published by the quests. */
public interface StoryLookup {
    /** The scene that belongs to what the player is doing now: a file of {@code scenes}, or empty if nobody is to be there. */
    Optional<String> scene(ServerPlayer player);

    /** Who lies in wait for the player now: a file of {@code ambushes}, or empty if nobody does (decision 0067). */
    Optional<String> ambush(ServerPlayer player);
}
