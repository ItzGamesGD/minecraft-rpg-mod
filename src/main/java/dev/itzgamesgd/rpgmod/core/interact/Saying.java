package dev.itzgamesgd.rpgmod.core.interact;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Effect;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerPlayer;

/**
 * One thing somebody says to a player, and what the player can answer to it (decision 0085). Either only its translation
 * key or
 *
 * <pre>{@code
 * {"text": "say.rpgmod.x",
 *  "by": "young_man",                               // optional: somebody else who stands beside them, named npc.rpgmod.<by>;
 *                                                   // it is left out while they do not
 *  "when": {"type": "rpgmod:unlocked", ...},        // optional: it is left out while that is not so
 *  "answers": [                                     // optional, two to four
 *    {"label": "answer.rpgmod.x",                   // the player's own words
 *     "says": ["say.rpgmod.y"],                     // what is said to that, by whoever has asked; sayings as well
 *     "effects": [{"type": "rpgmod:unlock", ...}]}  // optional: what comes of it, see Rules
 *  ]}
 * }</pre>
 */
public record Saying(String text, Optional<String> by, Optional<Condition> when, List<Answer> answers) {
    /** What the window has room for. */
    private static final int MOST = 4;

    public record Answer(String label, List<Saying> says, List<Effect> effects) {
        public Answer {
            says = List.copyOf(says);
            effects = List.copyOf(effects);
        }
    }

    public Saying {
        answers = List.copyOf(answers);
    }

    /** Only words. */
    public static Saying of(String text) {
        return new Saying(text, Optional.empty(), Optional.empty(), List.of());
    }

    /** One of them alone, or a list. */
    public static List<Saying> parse(JsonElement element, String where) {
        if (!element.isJsonArray()) return List.of(one(element, where));
        List<Saying> all = new ArrayList<>();
        for (JsonElement entry : element.getAsJsonArray()) all.add(one(entry, where + "[" + all.size() + "]"));
        if (all.isEmpty()) throw new IllegalArgumentException(where + " is empty");
        return List.copyOf(all);
    }

    private static Saying one(JsonElement element, String where) {
        if (element.isJsonPrimitive()) {
            if (element.getAsString().isBlank()) throw new IllegalArgumentException(where + " must be a text");
            return of(element.getAsString());
        }
        Fields fields = Fields.of(element, where);
        List<Answer> answers = new ArrayList<>();
        if (fields.has("answers")) for (JsonElement entry : fields.list("answers")) answers.add(answer(Fields.of(entry, fields.at("answers") + "[" + answers.size() + "]")));
        if (answers.size() == 1 || answers.size() > MOST) throw new IllegalArgumentException(fields.at("answers") + " needs two to " + MOST + " answers to choose from");
        Optional<String> by = fields.optionalText("by");
        Saying saying = new Saying(fields.text("text"), by, fields.has("when") ? Optional.of(Rules.condition(fields.get("when"), fields.at("when"))) : Optional.empty(),
                answers.stream().map(answer -> new Answer(answer.label(), answer.says().stream().map(said -> said.unlessBy(by)).toList(), answer.effects())).toList());
        fields.end();
        return saying;
    }

    private static Answer answer(Fields fields) {
        Answer answer = new Answer(fields.text("label"), parse(fields.get("says"), fields.at("says")),
                fields.has("effects") ? Rules.effects(fields.list("effects"), fields.at("effects")) : List.of());
        // Whoever answers is answered.
        if (answer.says().stream().noneMatch(Saying::always)) throw new IllegalArgumentException(fields.at("says") + " needs something without a condition");
        fields.end();
        return answer;
    }

    private Saying unlessBy(Optional<String> person) {
        return by.isPresent() ? this : new Saying(text, person, when, answers);
    }

    /** Whether it is said whatever has happened and whoever is there. */
    public boolean always() {
        return by.isEmpty() && when.isEmpty();
    }

    /** Whether it is so now. Who says it is the caller's to ask. */
    public boolean fits(ServerPlayer player) {
        return when.isEmpty() || when.get().test(player);
    }

    /** Nothing but words of the one who is asked. */
    public boolean plain() {
        return always() && answers.isEmpty();
    }

    /** Every translation key in it. */
    public Stream<String> keys() {
        return Stream.concat(Stream.concat(Stream.of(text), by.stream().map(Saying::name)),
                answers.stream().flatMap(answer -> Stream.concat(Stream.of(answer.label()), answer.says().stream().flatMap(Saying::keys))));
    }

    /** What somebody who is no npc of a place is called. */
    public static String name(String person) {
        return "npc.rpgmod." + person;
    }

    /** Reports ids that lead nowhere. */
    public void check(Consumer<String> problem) {
        when.ifPresent(condition -> condition.check(problem));
        for (Answer answer : answers) {
            answer.says().forEach(saying -> saying.check(problem));
            Rules.check(answer.effects(), problem);
        }
    }
}
