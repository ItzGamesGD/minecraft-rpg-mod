package dev.itzgamesgd.rpgmod.core;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Where the people of the RPG world stand, for features that point to one. Published by the npc feature. Empty in a
 * world that is not the 'RPG' world type, and for an npc there is no file for.
 */
public interface NpcLookup {
    /** The column someone stands on. The height is the caller's to find. */
    Optional<BlockPos> column(MinecraftServer server, String npcId);

    /** The same as this player finds them: someone of the story is wherever this player's own one is (decision 0085). */
    Optional<BlockPos> column(ServerPlayer player, String npcId);

    /** Where the feet of someone on a floor of a building are. Empty for whoever stands under the open sky. */
    Optional<BlockPos> indoors(ServerLevel level, String npcId);

    /** Whoever has come to tell this player something in a scene, a file of {@code scenes}, once they are to be seen. */
    Optional<BlockPos> teller(ServerPlayer player, String scene);

    /** Whether there can be someone of that id to talk with. */
    boolean knows(String npcId);

    /** Has someone next to the player speak to them, as if they had been asked. False if they are not there. */
    boolean talk(ServerPlayer player, String npcId);
}
