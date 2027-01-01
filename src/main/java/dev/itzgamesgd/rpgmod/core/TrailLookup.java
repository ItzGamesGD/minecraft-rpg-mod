package dev.itzgamesgd.rpgmod.core;

import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;

/**
 * Where the roads of the RPG world run (decision 0032), for features that put something beside one. Published by the
 * zone feature. Empty in a world that is not the 'RPG' world type, and for a road or a stretch the layout does not have.
 */
public interface TrailLookup {
    /**
     * A column at a road. The height is the caller's to find.
     *
     * @param at   blocks along the road from its start
     * @param side blocks to the right of whoever walks it from its start, or to the left if negative; 0 is its middle
     */
    Optional<BlockPos> column(MinecraftServer server, String trailId, int at, int side);

    /** How many blocks along the road its nearest spot to this column is. Empty if that is farther than {@code within}. */
    OptionalInt along(MinecraftServer server, String trailId, double x, double z, double within);

    /** @param rest how many blocks it still is from there */
    record Next(BlockPos at, int rest) {
    }

    /** The next spot for somebody on their way from one column to the other, along the roads (decision 0104). Empty if they had better go straight. */
    Optional<Next> toward(MinecraftServer server, BlockPos from, BlockPos to);
}
