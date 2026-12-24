package dev.itzgamesgd.rpgmod.core;

import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;

/** Where a kind of mob can be found, for features that send someone to hunt it (decision 0043). Published by combat. */
public interface HuntLookup {
    /** The nearest place where one of these waits now, or will be once the player comes near. The height is of no use. */
    Optional<BlockPos> nearest(ServerPlayer player, Predicate<EntityType<?>> wanted);
}
