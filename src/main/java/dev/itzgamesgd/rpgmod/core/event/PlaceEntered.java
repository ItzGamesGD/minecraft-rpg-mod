package dev.itzgamesgd.rpgmod.core.event;

import net.minecraft.server.level.ServerPlayer;

/**
 * A player came into a place of the RPG world, such as {@code forest_village}. Posted again whenever they come back,
 * and once after joining inside one, so listeners decide themselves what only happens the first time.
 */
public record PlaceEntered(ServerPlayer player, String place) {
}
