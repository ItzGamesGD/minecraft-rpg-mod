package dev.itzgamesgd.rpgmod.quest;

import dev.itzgamesgd.rpgmod.core.rule.Condition;
import net.minecraft.server.level.ServerPlayer;

/** {@code {"type": "rpgmod:request_taken"}}: whether the player is at a guild request or has been paid for one. */
record RequestTaken() implements Condition {
    @Override
    public boolean test(ServerPlayer player) {
        return Requests.any(player);
    }
}
