package dev.itzgamesgd.rpgmod.core;

import net.minecraft.server.level.ServerPlayer;

/** What the boss core in a player's armor changes elsewhere (decision 0097). Published by gear. */
public interface BossCoreLookup {
    /** How many times as strong it makes their counter: 1 without one that does. */
    double counter(ServerPlayer player);
}
