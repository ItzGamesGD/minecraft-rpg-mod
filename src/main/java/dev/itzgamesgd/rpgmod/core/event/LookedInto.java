package dev.itzgamesgd.rpgmod.core.event;

import net.minecraft.server.level.ServerPlayer;

/** A player has touched something of the story that lies there for them (decision 0085), see {@link dev.itzgamesgd.rpgmod.core.FindLookup}. */
public record LookedInto(ServerPlayer player, String find) {
}
