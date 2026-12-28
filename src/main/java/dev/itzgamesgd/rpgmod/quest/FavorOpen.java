package dev.itzgamesgd.rpgmod.quest;

import dev.itzgamesgd.rpgmod.core.rule.Condition;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

/** Whether somebody has a favor to ask that the player is not at yet: {@code {"type": "rpgmod:favor_open", "request": "withered_flowers"}} (decision 0085). */
record FavorOpen(String request) implements Condition {
    @Override
    public boolean test(ServerPlayer player) {
        return QuestModule.quests().requests().waits(player, request);
    }

    @Override
    public void check(Consumer<String> problem) {
        if (!QuestModule.quests().requests().knows(request, Optional.empty())) problem.accept("names unknown request " + request);
    }
}
