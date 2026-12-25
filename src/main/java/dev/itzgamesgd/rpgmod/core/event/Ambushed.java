package dev.itzgamesgd.rpgmod.core.event;

import net.minecraft.server.level.ServerPlayer;

/** Someone lay in wait for the player, who could only lose, and it is over (decision 0065). */
public record Ambushed(ServerPlayer player, String ambush) {
}
