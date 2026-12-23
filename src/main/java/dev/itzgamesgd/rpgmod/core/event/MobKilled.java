package dev.itzgamesgd.rpgmod.core.event;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

/**
 * A mob died and this player had a part in it. Posted once for each such player, so rewards and quest progress stay
 * personal (decision 0020): players who fight together do not race for the last hit.
 */
public record MobKilled(ServerPlayer player, Mob mob) {
}
