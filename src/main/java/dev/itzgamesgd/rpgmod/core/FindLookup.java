package dev.itzgamesgd.rpgmod.core;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/**
 * What only one player sees of the story and can look into (decision 0085), by the id of the sight it belongs to. Published
 * by the npc feature, which posts {@link dev.itzgamesgd.rpgmod.core.event.LookedInto} when it is touched.
 */
public interface FindLookup {
    boolean known(String find);

    /** The column where this player finds it. */
    Optional<BlockPos> where(ServerPlayer player, String find);
}
