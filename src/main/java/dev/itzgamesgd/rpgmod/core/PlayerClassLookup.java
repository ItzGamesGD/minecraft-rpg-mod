package dev.itzgamesgd.rpgmod.core;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;

/**
 * The class a player picked on the class selection screen (DESIGN §1, decision 0016), for other features: combat
 * experiments, smithing breakthroughs, quests. Published by the combat feature. Empty while the player has not picked.
 * Class ids are the file names under {@code data/rpgmod/classes/}, for example {@code swordsman}.
 */
public interface PlayerClassLookup {
    Optional<String> classOf(MinecraftServer server, UUID player);
}
