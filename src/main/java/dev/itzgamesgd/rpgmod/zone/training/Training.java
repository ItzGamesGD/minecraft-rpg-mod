package dev.itzgamesgd.rpgmod.zone.training;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.Toughness;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.data.Json;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Effect;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/**
 * One exercise, read from {@code data/rpgmod/training/<id>.json} (decision 0063). It is either a {@code trial}, blows to
 * dodge or parry, or a {@code hold}, enemies that keep coming until the time is up. Nobody dies in it, nothing in it is
 * worth anything by itself, and each mark is paid once.
 *
 * <pre>{@code
 * {
 *   "name": "training.rpgmod.knight_trial",  // <name>.about, <name>.goal, <name>.record and <name>.locked are there too
 *   "order": 1,                              // in the window
 *   "npc": "royal_knight",                   // who leads into it
 *   "when": {...},                           // optional: whom it is open for, see Rules
 *   "room": "training_ring",                 // structure/room/<room>.nbt; its second layer is the floor
 *   "reach": 11,                             // from its middle to the walls
 *   "start": [0, 6],                         // from its middle, where one arrives and looks north
 *   "leave": [0, 10],                        // the way back out
 *   "trial": {"mob": "rpgmod:sparring_knight", "at": [0, -4], "answers": 10, "hits": 3,
 *     "answer": "parry"},                    // optional: only this counts, dodge or parry (decision 0111)
 *   "teaches": [...],                        // optional: effects the moment it begins, as a lesson that opens a key
 *   "hold": {"seconds": 90, "from": [[-9, -9], [9, -9]],               // where they come out
 *     "stages": [{"after": 0, "at_once": 3, "mobs": ["rpgmod:mossear_goblin"], "tougher": {...}}]},   // once so many are down
 *   "marks": [{"at": 10, "rewards": [...]}]  // effects, the first time the record gets there
 * }
 * }</pre>
 */
public record Training(String name, int order, String npc, Optional<Condition> when, Identifier room, int reach, Spot start, Spot leave,
                       Optional<Trial> trial, Optional<Hold> hold, List<Effect> teaches, List<Mark> marks) {
    /** From the middle of the room. */
    public record Spot(int x, int z) {
        static Spot parse(JsonElement element, String where, int reach) {
            if (!element.isJsonArray() || element.getAsJsonArray().size() != 2) throw new IllegalArgumentException(where + " must be [x, z]");
            Spot spot = new Spot(Json.integer(element.getAsJsonArray().get(0), where), Json.integer(element.getAsJsonArray().get(1), where));
            if (Math.abs(spot.x) >= reach || Math.abs(spot.z) >= reach) throw new IllegalArgumentException(where + " is not inside the room");
            return spot;
        }
    }

    /** @param hits so many blows that land, and it is over  @param answer only dodges or only parries count, if it says */
    public record Trial(Identifier mob, Spot at, int answers, int hits, Optional<String> answer) {
        static final String DODGE = "dodge";
        static final String PARRY = "parry";

        /** Whether this answer to a blow counts. */
        public boolean counts(boolean parried) {
            return answer.isEmpty() || answer.get().equals(parried ? PARRY : DODGE);
        }
    }

    /** @param after so many are down */
    public record Stage(int after, int atOnce, List<Identifier> mobs, Toughness toughness) {
    }

    public record Hold(int seconds, List<Spot> from, List<Stage> stages) {
        /** What comes once so many are down. */
        Stage stage(int down) {
            return stages.stream().filter(stage -> stage.after <= down).reduce((a, b) -> b).orElseThrow();
        }
    }

    public record Mark(int at, List<Effect> rewards) {
    }

    static Training parse(JsonElement element) {
        Fields fields = Fields.of(element, "training");
        int reach = fields.whole("reach", 5, 24);
        Optional<Trial> trial = Optional.empty();
        if (fields.has("trial")) {
            Fields f = Fields.of(fields.get("trial"), fields.at("trial"));
            Optional<String> answer = f.optionalText("answer");
            if (answer.isPresent() && !answer.get().equals(Trial.DODGE) && !answer.get().equals(Trial.PARRY)) throw new IllegalArgumentException(f.at("answer") + " must be dodge or parry");
            trial = Optional.of(new Trial(Identifier.parse(f.text("mob")), Spot.parse(f.get("at"), f.at("at"), reach), f.whole("answers", 1, 1000), f.whole("hits", 1, 1000), answer));
            f.end();
        }
        Optional<Hold> hold = fields.has("hold") ? Optional.of(hold(Fields.of(fields.get("hold"), fields.at("hold")), reach)) : Optional.empty();
        if (trial.isPresent() == hold.isPresent()) throw new IllegalArgumentException("it must be either a trial or a hold");
        List<Mark> marks = new ArrayList<>();
        for (JsonElement one : fields.list("marks")) {
            Fields f = Fields.of(one, fields.at("marks") + "[" + marks.size() + "]");
            Mark mark = new Mark(f.whole("at", 1, 100000), Rules.effects(f.list("rewards"), f.at("rewards")));
            f.end();
            if (!marks.isEmpty() && marks.getLast().at >= mark.at) throw new IllegalArgumentException("each mark must be above the one before");
            marks.add(mark);
        }
        if (trial.isPresent() && !marks.isEmpty() && marks.getLast().at > trial.get().answers) throw new IllegalArgumentException("a mark is above what the trial asks for");
        Training training = new Training(fields.text("name"), fields.whole("order", 0, 1000), fields.text("npc"),
                fields.has("when") ? Optional.of(Rules.condition(fields.get("when"), fields.at("when"))) : Optional.empty(),
                Identifier.fromNamespaceAndPath("rpgmod", "room/" + fields.text("room")), reach, Spot.parse(fields.get("start"), fields.at("start"), reach),
                Spot.parse(fields.get("leave"), fields.at("leave"), reach), trial, hold,
                fields.has("teaches") ? Rules.effects(fields.list("teaches"), fields.at("teaches")) : List.of(), List.copyOf(marks));
        fields.end();
        return training;
    }

    private static Hold hold(Fields fields, int reach) {
        List<Spot> from = new ArrayList<>();
        for (JsonElement one : fields.list("from")) from.add(Spot.parse(one, fields.at("from") + "[" + from.size() + "]", reach));
        if (from.isEmpty()) throw new IllegalArgumentException(fields.at("from") + " is empty");
        List<Stage> stages = new ArrayList<>();
        for (JsonElement one : fields.list("stages")) {
            Fields f = Fields.of(one, fields.at("stages") + "[" + stages.size() + "]");
            List<Identifier> mobs = f.list("mobs").stream().map(mob -> Identifier.parse(mob.getAsString())).toList();
            if (mobs.isEmpty()) throw new IllegalArgumentException(f.at("mobs") + " is empty");
            Stage stage = new Stage(f.whole("after", 0, 100000), f.whole("at_once", 1, 20), mobs, Toughness.parse(f));
            f.end();
            if (stages.isEmpty() ? stage.after != 0 : stages.getLast().after >= stage.after) throw new IllegalArgumentException("stages must begin after 0 and rise");
            stages.add(stage);
        }
        if (stages.isEmpty()) throw new IllegalArgumentException(fields.at("stages") + " is empty");
        Hold hold = new Hold(fields.whole("seconds", 5, 3600), List.copyOf(from), List.copyOf(stages));
        fields.end();
        return hold;
    }

    /** Every mob it may bring. */
    List<Identifier> mobs() {
        List<Identifier> mobs = new ArrayList<>();
        trial.ifPresent(t -> mobs.add(t.mob));
        hold.ifPresent(h -> h.stages.forEach(stage -> mobs.addAll(stage.mobs)));
        return mobs;
    }

    /** What the texts about it have as their numbers. */
    Object[] numbers() {
        return trial.map(t -> new Object[] {t.answers, t.hits}).orElseGet(() -> new Object[] {hold.orElseThrow().seconds});
    }
}
