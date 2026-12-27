package dev.itzgamesgd.rpgmod.quest;

import dev.itzgamesgd.rpgmod.core.rule.Condition;
import net.minecraft.server.level.ServerPlayer;

/** {@code {"type": "rpgmod:requests_done", "count": 1}}: whether the player has been paid for so many guild requests. */
record RequestsDone(int count) implements Condition {
    @Override
    public boolean test(ServerPlayer player) {
        return Requests.done(player) >= count;
    }

    @Override
    public void fulfil(ServerPlayer player) {
        QuestModule.quests().requests().have(player, count);
    }
}
