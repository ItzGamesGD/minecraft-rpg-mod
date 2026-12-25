package dev.itzgamesgd.rpgmod.core.rule;

import net.minecraft.server.level.ServerPlayer;

/** A condition about how many there are, so that whoever speaks of it can say the number (decision 0061). */
public interface Counting extends Condition {
    int count(ServerPlayer player);
}
