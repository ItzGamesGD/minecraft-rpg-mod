package dev.itzgamesgd.rpgmod.core;

import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** What other features ask about fighting. Published by combat. */
public interface CombatLookup {
    /**
     * @param name     translation key; its description is under {@code <name>.about}
     * @param icon     a sprite of 16 x 16
     * @param cooldown in seconds
     * @param damage   against one enemy, with the player's attack and the points in the slot
     */
    record SkillInfo(String name, Identifier icon, int mana, double cooldown, double damage) {
    }

    /** Until a few seconds after the last blow, and while someone is after the player. */
    boolean fighting(ServerPlayer player);

    /** What a skill would be for this player in this slot, counted from 0. */
    Optional<SkillInfo> skill(ServerPlayer player, Identifier skill, int slot);

    /** Shows them the status window, which leads to every other one about themselves. */
    void openStatus(ServerPlayer player);

    /** Restores mana without going over the player's cap. */
    void giveMana(ServerPlayer player, int amount);
}
