package dev.itzgamesgd.rpgmod.quest;

import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Whether the main path has come to one stage and not yet to another (decision 0081):
 * {@code {"type": "rpgmod:story", "from": "undercroft.wake", "until": "merchant_road.ride"}}. A stage is named by its quest
 * and the last word of its text; either end may be left out.
 */
record InStory(Optional<String> from, Optional<String> until) implements Condition {
    static InStory parse(Fields fields) {
        InStory story = new InStory(fields.optionalText("from"), fields.optionalText("until"));
        if (story.from.isEmpty() && story.until.isEmpty()) throw new IllegalArgumentException(fields.at("from") + " or until is needed");
        return story;
    }

    @Override
    public boolean test(ServerPlayer player) {
        Quests quests = QuestModule.quests();
        return from.map(stage -> quests.reached(player, stage)).orElse(true) && until.map(stage -> !quests.reached(player, stage)).orElse(true);
    }

    @Override
    public void check(Consumer<String> problem) {
        from.filter(stage -> !QuestModule.quests().knows(stage)).ifPresent(stage -> problem.accept("begins at unknown stage " + stage));
        until.filter(stage -> !QuestModule.quests().knows(stage)).ifPresent(stage -> problem.accept("ends at unknown stage " + stage));
    }
}
