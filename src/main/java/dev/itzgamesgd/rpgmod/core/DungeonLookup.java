package dev.itzgamesgd.rpgmod.core;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;

/** What other features ask about dungeons. Published by the zone feature. */
public interface DungeonLookup {
    /** The column its gate stands on. Empty in a world that is not the 'RPG' world type, and for a dungeon there is no file for. */
    Optional<BlockPos> gate(MinecraftServer server, String dungeon);
}
