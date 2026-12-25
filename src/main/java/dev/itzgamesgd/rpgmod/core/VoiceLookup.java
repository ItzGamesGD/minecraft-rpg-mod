package dev.itzgamesgd.rpgmod.core;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Lets someone of the story speak, for features that have them (decision 0065). Published by the npc feature. */
public interface VoiceLookup {
    /** Puts words over that head for this player only, and into their chat. Returns how many ticks they stay. */
    int speak(ServerPlayer listener, LivingEntity speaker, Component text);
}
