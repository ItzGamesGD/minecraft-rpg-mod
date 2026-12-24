package dev.itzgamesgd.rpgmod.core.event;

import net.minecraft.server.level.ServerPlayer;

/** A player came into a region of the RPG world, such as {@code plains}. Posted like {@link PlaceEntered}. */
public record RegionEntered(ServerPlayer player, String region) {
}
