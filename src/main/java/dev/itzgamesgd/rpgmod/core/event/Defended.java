package dev.itzgamesgd.rpgmod.core.event;

import net.minecraft.server.level.ServerPlayer;

/**
 * A night in which a player stood by the people of a place is over for them (decision 0069).
 *
 * @param defence a file of {@code defences}
 * @param night   which of its nights, counted from 1
 * @param held    false if they fell or walked away from it
 */
public record Defended(ServerPlayer player, String defence, int night, boolean held) {
}
