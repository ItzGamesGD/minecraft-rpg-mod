package dev.itzgamesgd.rpgmod.core;

import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** The class weapon a player carries, for features that show it (decision 0046). Published by gear. */
public interface WeaponLookup {
    /**
     * @param item   as it is now, with its level in its name
     * @param attack with the player's own 1, as the item's tooltip counts it
     */
    record Weapon(ItemStack item, int level, int maxLevel, double attack) {
    }

    /** Empty without a class, or while the weapon is not on the player. */
    Optional<Weapon> of(ServerPlayer player);

    /** The techniques that upgrades of it have opened (decision 0073), as ids of {@code techniques} files. */
    List<String> techniques(ServerPlayer player);
}
