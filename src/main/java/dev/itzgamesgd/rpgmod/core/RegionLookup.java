package dev.itzgamesgd.rpgmod.core;

import java.util.List;
import java.util.Optional;
import net.minecraft.server.MinecraftServer;

/**
 * Which region of the RPG world a column belongs to (decision 0013). Published by the zone feature; read by any
 * feature that needs to know where the player is, for example region levels. Everything here is about the
 * overworld. In a world that is not the 'RPG' world type there are no regions and every answer is empty.
 */
public interface RegionLookup {
    /** The region id at a block column, or empty outside the map or outside an RPG world. */
    Optional<String> regionAt(MinecraftServer server, int blockX, int blockZ);

    /** Every region id of this world: the center region first, then the ring clockwise from north. */
    List<String> regionIds(MinecraftServer server);
}
