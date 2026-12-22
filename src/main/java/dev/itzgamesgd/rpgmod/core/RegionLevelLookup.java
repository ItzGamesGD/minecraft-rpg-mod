package dev.itzgamesgd.rpgmod.core;

import java.util.OptionalInt;
import net.minecraft.server.MinecraftServer;

/**
 * The level a region imposes on mobs, rewards and recommended gear (DESIGN §3). Published by the level feature from
 * {@code data/<namespace>/region_levels/*.json}. A region with no file has no level yet.
 */
public interface RegionLevelLookup {
    OptionalInt levelOf(String region);

    /** The level of the region at a block column of the overworld, or empty when there is none. */
    OptionalInt levelAt(MinecraftServer server, int blockX, int blockZ);
}
