package dev.itzgamesgd.rpgmod.core.event;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

/**
 * A mob's blow would have hit this player, who dodged or parried it.
 *
 * @param parried false for a dodge
 */
public record BlowAnswered(ServerPlayer player, Mob mob, boolean parried) {
}
