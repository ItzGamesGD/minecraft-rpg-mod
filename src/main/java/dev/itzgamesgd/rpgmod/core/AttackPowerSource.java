package dev.itzgamesgd.rpgmod.core;

import net.minecraft.server.level.ServerPlayer;

/**
 * Where combat reads the player's equipment attack multiplier (decision 0009: E1 keeps this hook for E5,
 * smithing breakthroughs). Nothing registers it yet, so combat uses 1.0.
 */
public interface AttackPowerSource {
    double attackMultiplier(ServerPlayer player);
}
