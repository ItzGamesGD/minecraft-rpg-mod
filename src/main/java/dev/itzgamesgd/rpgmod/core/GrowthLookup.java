package dev.itzgamesgd.rpgmod.core;

import java.util.Map;
import net.minecraft.server.level.ServerPlayer;

/** A player's level and what it has made of them (decision 0048). Published by level. */
public interface GrowthLookup {
    /**
     * @param experience  gathered towards the next level
     * @param needed      for the next level; 0 at the highest one
     * @param points      stat points not spent yet
     * @param spent       points in each stat; a stat without any is not in it
     * @param skillPoints all skill points so far; where they went is for whoever has the skills
     */
    record Growth(int level, int experience, int needed, int points, Map<Stat, Integer> spent, int skillPoints) {
    }

    Growth of(ServerPlayer player);

    /** What level and points add. Health, attack and defense are already in the player's attributes; the rest is for whoever keeps it. */
    double bonus(ServerPlayer player, Stat stat);

    double perPoint(Stat stat);

    /** Puts one free point into a stat. False if there is none. */
    boolean spend(ServerPlayer player, Stat stat);
}
