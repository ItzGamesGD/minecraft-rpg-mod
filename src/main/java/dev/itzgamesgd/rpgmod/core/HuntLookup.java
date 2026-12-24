package dev.itzgamesgd.rpgmod.core;

import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;

/** Where a kind of mob can be found, for features that send someone to hunt it (decision 0043). Published by combat. */
public interface HuntLookup {
    /**
     * The nearest to the player of those that wait now, or will once the player comes near. The height is of no use.
     *
     * @param around only those that belong this close to it: someone sent up the north road is not shown the south one
     */
    Optional<BlockPos> nearest(ServerPlayer player, Predicate<EntityType<?>> wanted, BlockPos around, int within);
}
