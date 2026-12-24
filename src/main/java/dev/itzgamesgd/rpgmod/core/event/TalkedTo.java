package dev.itzgamesgd.rpgmod.core.event;

import net.minecraft.server.level.ServerPlayer;

/** A player began to talk to someone, by the npc's id. Posted every time, before the first line is on the screen. */
public record TalkedTo(ServerPlayer player, String npc) {
}
