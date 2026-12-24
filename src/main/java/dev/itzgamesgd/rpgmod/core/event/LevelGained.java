package dev.itzgamesgd.rpgmod.core.event;

import net.minecraft.server.level.ServerPlayer;

/** A player's experience was enough for a level, or for several at once. */
public record LevelGained(ServerPlayer player, int before, int now) {
}
