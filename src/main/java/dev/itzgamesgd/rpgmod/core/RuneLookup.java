package dev.itzgamesgd.rpgmod.core;

import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** The rune a player wears, for what it changes elsewhere (decision 0050). Published by gear. */
public interface RuneLookup {
    /** The skills it puts in place of the class's own, in the order of the slots. Empty without a rune. */
    List<Identifier> skills(ServerPlayer player);

    /** Shows them the window with their runes. */
    void open(ServerPlayer player);
}
