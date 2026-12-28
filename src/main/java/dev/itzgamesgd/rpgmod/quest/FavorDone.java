package dev.itzgamesgd.rpgmod.quest;

import dev.itzgamesgd.rpgmod.core.rule.Condition;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

/** Whether the player has done somebody a favor: {@code {"type": "rpgmod:favor_done", "request": "withered_flowers"}} (decision 0085). */
record FavorDone(String request) implements Condition {
    @Override
    public boolean test(ServerPlayer player) {
        return Requests.over(player, request);
    }

    @Override
    public void check(Consumer<String> problem) {
        if (!QuestModule.quests().requests().knows(request, Optional.empty())) problem.accept("names unknown request " + request);
    }
}
