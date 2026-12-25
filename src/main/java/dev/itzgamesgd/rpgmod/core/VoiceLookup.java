package dev.itzgamesgd.rpgmod.core;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Lets someone of the story speak, for features that have them (decision 0067). Published by the npc feature. */
public interface VoiceLookup {
    /** Shows this player only what that one says, with their face. Returns how many ticks it stays. */
    int speak(ServerPlayer listener, LivingEntity speaker, Component text);

    /** The same from someone who is heard but not there. */
    void call(ServerPlayer listener, Component name, Component text);
}
