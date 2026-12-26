package dev.itzgamesgd.rpgmod.core;

import net.minecraft.server.level.ServerPlayer;

/** Puts a player back to where everyone begins (decision 0080). Published by the combat feature, which knows the classes. */
public interface StartLookup {
    /** Nothing in the profile and the inventory but the class they had, or the first there is, and what it starts with. */
    void startOver(ServerPlayer player);
}
