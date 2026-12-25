package dev.itzgamesgd.rpgmod.quest;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Effect;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * One thing the guild pays for, as often as someone does it, read from {@code data/rpgmod/requests/<id>.json}
 * (decision 0054).
 *
 * <pre>{@code
 * {
 *   "name": "request.rpgmod.outer_goblins",
 *   "goal": { "text": "request.rpgmod.outer_goblins.goal", "target": "forest_hunting",     // like a stage of a quest
 *             "event": "rpgmod:mob_killed", "match": {"mob": "rpgmod:mossear_goblin"}, "count": 12 },
 *   "when": {"type": "rpgmod:quest_finished", "quest": "bandit_chief"},                    // optional: only offered then
 *   "rewards": [{"type": "rpgmod:give_money", "amount": 200}]
 * }
 * }</pre>
 */
record Request(String name, Quest.Stage goal, Optional<Condition> when, List<Effect> rewards) {
    /** What happens out there. The others belong to a conversation or a story. */
    private static final Set<String> GOALS = Set.of(Quest.MOB_KILLED, Quest.PLACE_ENTERED, Quest.DUNGEON_CLEARED);

    static Request parse(JsonElement element) {
        Fields fields = Fields.of(element, "request");
        Quest.Stage goal = Quest.stage(fields.get("goal"), "goal");
        if (!GOALS.contains(goal.event())) throw new IllegalArgumentException("a request cannot ask for " + goal.event());
        if (!goal.effects().isEmpty() || goal.again().isPresent() || goal.scene().isPresent()) throw new IllegalArgumentException("a goal has no effects, no again and no scene");
        List<Effect> rewards = Rules.effects(fields.list("rewards"), fields.at("rewards"));
        if (rewards.isEmpty()) throw new IllegalArgumentException("a request without rewards");
        Request request = new Request(fields.text("name"), goal,
                fields.has("when") ? Optional.of(Rules.condition(fields.get("when"), fields.at("when"))) : Optional.empty(), rewards);
        fields.end();
        return request;
    }
}
