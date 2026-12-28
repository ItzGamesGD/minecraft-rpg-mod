package dev.itzgamesgd.rpgmod.quest;

import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Whether the player is at a request of the guild, and at one of its stages if one is named (decision 0085):
 * {@code {"type": "rpgmod:request_at", "request": "withered_flowers", "stage": "flowers"}}.
 */
record AtRequest(String request, Optional<String> stage) implements Condition {
    static AtRequest parse(Fields fields) {
        return new AtRequest(fields.text("request"), fields.optionalText("stage"));
    }

    @Override
    public boolean test(ServerPlayer player) {
        return QuestModule.quests().requests().at(player, request, stage);
    }

    @Override
    public void check(Consumer<String> problem) {
        if (!QuestModule.quests().requests().knows(request, stage)) problem.accept("names unknown request " + request + stage.map(name -> " or its stage " + name).orElse(""));
    }
}
