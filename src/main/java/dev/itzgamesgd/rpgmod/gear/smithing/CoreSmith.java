package dev.itzgamesgd.rpgmod.gear.smithing;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;

/** The boss cores as the smith sees them: each is worked into an ornament for the class armor once (decision 0100). */
public interface CoreSmith {
    /** Every core there is, for the window. Empty while the player has none. */
    List<SmithingView.Core> cores(ServerPlayer player);

    SmithingTrack.Cost cost(String core);

    /** What {@link #forge} would do right now. {@link Smithing.Outcome#MAX_LEVEL} if it has been worked already. */
    Smithing.Outcome checkForging(ServerPlayer player, String core);

    /** Checks everything again and pays. */
    Smithing.Outcome forge(ServerPlayer player, String core);
}
