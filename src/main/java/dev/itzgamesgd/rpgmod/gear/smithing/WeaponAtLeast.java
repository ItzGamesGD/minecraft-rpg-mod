package dev.itzgamesgd.rpgmod.gear.smithing;

import dev.itzgamesgd.rpgmod.core.rule.Condition;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code {"type": "rpgmod:weapon_at_least", "tier": 0, "level": 3}}: whether the player's weapon has come this far. A
 * later tier is always further, whatever its level.
 */
record WeaponAtLeast(Smithing smithing, int tier, int level) implements Condition {
    @Override
    public boolean test(ServerPlayer player) {
        WeaponState weapon = smithing.state(player);
        return weapon.tier() > tier || weapon.tier() == tier && weapon.level() >= level;
    }

    @Override
    public void fulfil(ServerPlayer player) {
        smithing.reach(player, tier, level);
    }
}
