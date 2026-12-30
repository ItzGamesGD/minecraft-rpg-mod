package dev.itzgamesgd.rpgmod.quest;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Effect;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * One thing somebody pays for, read from {@code data/rpgmod/requests/<id>.json} (decision 0054). Most are the guild's own
 * and can be done again and again; the clerk pays for them:
 *
 * <pre>{@code
 * {
 *   "name": "request.rpgmod.outer_goblins",
 *   "goal": { "text": "request.rpgmod.outer_goblins.goal", "target": "forest_hunting",     // like a stage of a quest
 *             "event": "rpgmod:mob_killed", "match": {"mob": "rpgmod:mossear_goblin"}, "count": 12 },
 *   "when": {"type": "rpgmod:quest_finished", "quest": "bandit_chief"},                    // optional: only offered then
 *   "first": true,                                                                         // optional: from where the player hunts now, see Requests
 *   "rewards": [{"type": "rpgmod:give_money", "amount": 200}]
 * }
 * }</pre>
 *
 * <p>A favor is somebody's own story, there only once (decision 0085). Instead of a goal it has the one who {@code asks}, by
 * their name, and {@code stages} like those of a quest, which may have effects. In the first they ask for it, whether the
 * player has seen it on the board or only comes by; the last is a talk with whoever pays.
 */
record Request(String name, Optional<String> asks, boolean first, List<Quest.Stage> stages, Optional<Condition> when, List<Effect> rewards) {
    /** What happens out there. The others belong to a conversation or a story. */
    private static final Set<String> GOALS = Set.of(Quest.MOB_KILLED, Quest.PLACE_ENTERED, Quest.DUNGEON_CLEARED);
    private static final Set<String> FAVORS = Set.of(Quest.AGREED, Quest.MOB_KILLED, Quest.PLACE_ENTERED, Quest.TALKED_TO, Quest.SEARCHED);

    static Request parse(JsonElement element) {
        Fields fields = Fields.of(element, "request");
        Optional<String> asks = fields.optionalText("asks");
        List<Quest.Stage> stages = new ArrayList<>();
        if (asks.isEmpty()) stages.add(stage(fields.get("goal"), "goal", GOALS));
        else for (JsonElement one : fields.list("stages")) stages.add(stage(one, "stage " + (stages.size() + 1), FAVORS));
        if (asks.isEmpty() && !stages.getFirst().effects().isEmpty()) throw new IllegalArgumentException("a goal has no effects");
        if (asks.isPresent() && (stages.isEmpty() || !stages.getLast().event().equals(Quest.TALKED_TO))) throw new IllegalArgumentException("the last stage is a talk with whoever pays");
        for (Quest.Stage stage : stages) {
            if (asks.isPresent() && stage.event().equals(Quest.AGREED) != (stage == stages.getFirst())) throw new IllegalArgumentException("a favor is asked for in its first stage, and only there");
        }
        List<Effect> rewards = Rules.effects(fields.list("rewards"), fields.at("rewards"));
        if (rewards.isEmpty()) throw new IllegalArgumentException("a request without rewards");
        Request request = new Request(fields.text("name"), asks, fields.has("first") && fields.truth("first"), List.copyOf(stages),
                fields.has("when") ? Optional.of(Rules.condition(fields.get("when"), fields.at("when"))) : Optional.empty(), rewards);
        fields.end();
        return request;
    }

    private static Quest.Stage stage(JsonElement json, String where, Set<String> kinds) {
        Quest.Stage stage = Quest.stage(json, where);
        if (!kinds.contains(stage.event())) throw new IllegalArgumentException("a request cannot ask for " + stage.event());
        if (stage.again().isPresent() || stage.scene().isPresent() || stage.speaksFirst() || stage.traces().isPresent()) throw new IllegalArgumentException("a request has no again, no scene, no traces and nobody who speaks first");
        return stage;
    }

    /** Whether it is somebody's own story. */
    boolean favor() {
        return asks.isPresent();
    }

    /** Whether that is who asks for it. */
    boolean askedBy(String npc) {
        return stages.getFirst().waitsFor(Quest.AGREED, "npc", npc);
    }

    /** The stage someone is at who has done so many. A file that lost some leaves them at its last one. */
    Quest.Stage at(int stage) {
        return stages.get(Math.min(stage, stages.size() - 1));
    }
}
