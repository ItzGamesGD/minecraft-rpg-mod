package dev.itzgamesgd.rpgmod.core.event;

import net.minecraft.server.level.ServerPlayer;

/**
 * A ride beside a cart is over for a player (decision 0071).
 *
 * @param escort  a file of {@code escorts}
 * @param arrived false if they fell, left it behind, or the cart did not hold
 */
public record Escorted(ServerPlayer player, String escort, boolean arrived) {
}
