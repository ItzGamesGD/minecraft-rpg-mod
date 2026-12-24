package dev.itzgamesgd.rpgmod.core;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;

/**
 * Where the people of the RPG world stand, for features that point to one. Published by the npc feature. Empty in a
 * world that is not the 'RPG' world type, and for an npc there is no file for.
 */
public interface NpcLookup {
    /** The column someone stands on. The height is the caller's to find. */
    Optional<BlockPos> column(MinecraftServer server, String npcId);
}
