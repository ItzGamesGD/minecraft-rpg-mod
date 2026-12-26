package dev.itzgamesgd.rpgmod.core.event;

import net.minecraft.server.level.ServerPlayer;

/** Someone of the story has said their last line to this player where the scene leads (decision 0079). */
public record SceneTold(ServerPlayer player, String scene) {
}
