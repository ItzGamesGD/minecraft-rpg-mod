package dev.itzgamesgd.rpgmod.gear.enchant;

import dev.itzgamesgd.rpgmod.core.rule.Condition;
import net.minecraft.server.level.ServerPlayer;

/** {@code {"type": "rpgmod:enchanted"}}: whether the player's weapon bears an enchant, whichever it is (decision 0090). */
record Enchanted(Enchants enchants) implements Condition {
    @Override
    public boolean test(ServerPlayer player) {
        return enchants.currentId(player).isPresent();
    }

    /** With the first one of the window, and as if it had been put on there: the free one is used up. */
    @Override
    public void fulfil(ServerPlayer player) {
        if (!test(player)) enchants.first(player);
    }
}
