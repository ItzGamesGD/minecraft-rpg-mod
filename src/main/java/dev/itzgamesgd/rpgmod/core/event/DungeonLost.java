package dev.itzgamesgd.rpgmod.core.event;

import net.minecraft.server.level.ServerPlayer;

/**
 * A player has fallen to what the story keeps in the last room of a dungeon, and wakes where it wants them (decision 0069).
 *
 * @param dungeon a file of {@code dungeons}
 */
public record DungeonLost(ServerPlayer player, String dungeon) {
}
