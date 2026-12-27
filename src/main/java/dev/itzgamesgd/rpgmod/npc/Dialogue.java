package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.interact.Interactions;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * What someone says and what can be answered, read from {@code data/rpgmod/dialogues/<id>.json}.
 *
 * <pre>{@code
 * {
 *   "text": ["dialogue.rpgmod.royal_smith.hello", "..."],   // translation keys; one is picked each time. See Line: of those with a
 *                                                           // condition that holds if there are any, or else of those without
 *   "options": [
 *     {"label": "...", "action": "rpgmod:smithing"},         // does something, see core.interact
 *     {"label": "...", "say": "dialogue.rpgmod.x.road",      // only gets this answer
 *      "when": {...}}                                        // optional: only then
 *   ]
 * }
 * }</pre>
 */
public record Dialogue(List<Line> text, List<Option> options) {
    /** Exactly one of {@code action} and {@code say} is there. */
    public record Option(String label, Optional<Identifier> action, Optional<String> say, Optional<Condition> when) {
        boolean fits(ServerPlayer player) {
            return when.isEmpty() || when.get().test(player);
        }
    }

    public Dialogue {
        text = List.copyOf(text);
        options = List.copyOf(options);
    }

    static Dialogue parse(JsonElement element) {
        Fields fields = Fields.of(element, "dialogue");
        List<Line> text = fields.get("text").isJsonArray() ? Line.parse(fields.list("text"), "text") : List.of(new Line(fields.text("text"), Optional.empty(), Optional.empty()));
        // Whatever has happened, there is a greeting.
        if (text.stream().noneMatch(line -> line.when().isEmpty())) throw new IllegalArgumentException("text needs something without a condition");
        List<Option> options = new ArrayList<>();
        if (fields.has("options")) {
            for (JsonElement entry : fields.list("options")) {
                Fields option = Fields.of(entry, "options[" + options.size() + "]");
                if (option.has("action") == option.has("say")) throw new IllegalArgumentException("an option needs a label and either action or say");
                options.add(new Option(option.text("label"), option.optionalText("action").map(Identifier::parse), option.optionalText("say"),
                        option.has("when") ? Optional.of(Rules.condition(option.get("when"), option.at("when"))) : Optional.empty()));
                option.end();
            }
        }
        fields.end();
        return new Dialogue(text, options);
    }

    void check(Consumer<String> problem) {
        text.forEach(line -> line.check(problem));
        for (Option option : options) {
            option.action.filter(action -> !Interactions.exists(action)).ifPresent(action -> problem.accept("offers unknown action " + action));
            option.when.ifPresent(condition -> condition.check(problem));
        }
    }

    /** What may be said now for a greeting: what fits best of all. */
    List<Line> greetings(ServerPlayer player) {
        List<Line> news = text.stream().filter(line -> line.when().isPresent() && line.fits(player)).toList();
        return news.isEmpty() ? text.stream().filter(line -> line.when().isEmpty()).toList() : news;
    }

    List<Option> options(ServerPlayer player) {
        return options.stream().filter(option -> option.fits(player)).toList();
    }
}
