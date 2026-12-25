package dev.itzgamesgd.rpgmod.core;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** Where the cart is that a player sees safely along a road, for features that point to it (decision 0071). Published by the npc feature. */
public interface EscortLookup {
    /**
     * Where this player has to be now: whoever attacks the cart, the cart itself, or the spot at which it waits. The
     * height is of no use. Empty in a world without that road.
     *
     * @param escort a file of {@code escorts}
     */
    Optional<BlockPos> where(ServerPlayer player, String escort);
}
