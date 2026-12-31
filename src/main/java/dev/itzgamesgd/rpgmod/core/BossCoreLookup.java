package dev.itzgamesgd.rpgmod.core;

import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** What the boss core in a player's armor changes elsewhere (decision 0097). Published by gear. */
public interface BossCoreLookup {
    /**
     * @param item  for a window: its picture and its name
     * @param about what it does
     * @param works whether it does so now, or rests
     */
    record InArmor(ItemStack item, Component about, boolean works) {
    }

    /** How many times as strong it makes their counter: 1 without one that does. */
    double counter(ServerPlayer player);

    /** The one in their armor. */
    Optional<InArmor> of(ServerPlayer player);
}
