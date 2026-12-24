package dev.itzgamesgd.rpgmod.core.event;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

/**
 * A boss's fight is over and it still stands: everyone left or fell. Posted once for each player who was in it and is
 * still on the server (decision 0040).
 */
public record BossFightLost(ServerPlayer player, Mob boss) {
}
