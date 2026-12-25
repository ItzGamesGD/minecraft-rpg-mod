package dev.itzgamesgd.rpgmod.core.event;

import net.minecraft.server.level.ServerPlayer;

/** A dungeon was cleared (decision 0055). Posted once for everyone who was there to the end. */
public record DungeonCleared(ServerPlayer player, String dungeon) {
}
