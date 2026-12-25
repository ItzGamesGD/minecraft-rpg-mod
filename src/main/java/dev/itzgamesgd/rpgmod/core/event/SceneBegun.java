package dev.itzgamesgd.rpgmod.core.event;

import net.minecraft.server.level.ServerPlayer;

/**
 * Someone of the story has turned up for this player (decision 0057). Posted again when they come back after the player
 * was gone, so listeners decide themselves what only happens the first time.
 */
public record SceneBegun(ServerPlayer player, String scene) {
}
