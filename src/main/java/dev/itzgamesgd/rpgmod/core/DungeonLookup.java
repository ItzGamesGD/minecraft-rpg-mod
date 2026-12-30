package dev.itzgamesgd.rpgmod.core;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** What other features ask about dungeons. Published by the zone feature. */
public interface DungeonLookup {
    /**
     * Where the player goes to get to its gate: whoever has never cleared it is led along its road, if it has one (decision
     * 0095). Empty in a world that is not the 'RPG' world type, and for a dungeon there is no file for.
     */
    Optional<BlockPos> way(ServerPlayer player, String dungeon);

    /** Whether the player has cleared it before. */
    boolean cleared(ServerPlayer player, String dungeon);
}
