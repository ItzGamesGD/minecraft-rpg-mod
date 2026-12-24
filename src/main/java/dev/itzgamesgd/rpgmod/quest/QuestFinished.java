package dev.itzgamesgd.rpgmod.quest;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

/** Whether the player has finished a quest: {@code {"type": "rpgmod:quest_finished", "quest": "first_road"}} (decision 0053). */
record QuestFinished(String quest) implements Condition {
    @Override
    public boolean test(ServerPlayer player) {
        return QuestModule.quests().finished(player, quest);
    }

    @Override
    public void check(Consumer<String> problem) {
        if (!DataFolders.has("quests", RpgIds.id(quest))) problem.accept("names unknown quest " + quest);
    }
}
