package dev.itzgamesgd.rpgmod.combat.fight;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.data.Json;
import java.util.ArrayList;
import java.util.List;

/**
 * One attack of a boss or of any other fighter (decision 0082), as its file has it:
 *
 * <pre>{@code
 * {
 *   "animation": "flurry",               // see Action.ATTACKS
 *   "length": 70,                        // ticks until it is over; what is left after its last blow is the opening
 *   "strikes": [12, 22, 32,              // ticks at which a blow falls, or a blow that is different from the others
 *     {"at": 48, "shape": "line", "reach": 5, "width": 1.6, "damage": 7, "parryable": false, "aims": 10}],
 *   "damage": 4, "shape": "arc", "reach": 4, "degrees": 130, "parryable": true,      // of every blow that says nothing else
 *   "moves": [{"from": 44, "to": 48, "way": "ahead", "blocks": 3}]                   // optional, see Step
 * }
 * }</pre>
 *
 * The shapes and the other fields of a blow are in {@link Blow}.
 */
public record Attack(String animation, int length, List<Blow> blows, List<Step> steps) {
    static final int LONGEST = 200;
    /** Someone who was hit cannot be hit again any sooner. */
    private static final int BETWEEN = 10;

    /** Reads its own fields and leaves the others to whoever has it. */
    public static Attack parse(Fields fields) {
        List<Blow> blows = new ArrayList<>();
        for (JsonElement strike : fields.list("strikes")) {
            JsonElement blow = strike;
            if (!strike.isJsonObject()) {
                JsonObject at = new JsonObject();
                at.addProperty("at", Json.integer(strike, fields.at("strikes")));
                blow = at;
            }
            Fields one = Fields.of(blow, fields.at("strikes") + "[" + blows.size() + "]");
            blows.add(Blow.parse(one, fields));
            one.end();
        }
        for (int i = 1; i < blows.size(); i++) {
            if (blows.get(i).at() - blows.get(i - 1).until() < BETWEEN) throw new IllegalArgumentException(fields.at("strikes") + " must be at least " + BETWEEN + " ticks apart");
        }
        int length = fields.whole("length", 1, LONGEST);
        if (length <= blows.getLast().until()) throw new IllegalArgumentException(fields.at("length") + " must be above the last strike");
        List<Step> steps = new ArrayList<>();
        if (fields.has("moves")) for (JsonElement move : fields.list("moves")) steps.add(Step.parse(move, fields.at("moves") + "[" + steps.size() + "]"));
        for (Step step : steps) if (step.to() >= length) throw new IllegalArgumentException(fields.at("moves") + " must be over before it is");
        String animation = fields.text("animation");
        if (!Action.ATTACKS.contains(animation)) throw new IllegalArgumentException(fields.at("animation") + " must be one of " + Action.ATTACKS);
        return new Attack(animation, length, List.copyOf(blows), List.copyOf(steps));
    }

    /** The ticks at which its blows fall. */
    public List<Integer> strikes() {
        return blows.stream().map(Blow::at).toList();
    }

    /** Whether every blow of it can be turned aside. */
    public boolean parryable() {
        return blows.stream().allMatch(Blow::parryable);
    }

    public Action action() {
        return new Action(animation, strikes(), length, blows.getLast().until());
    }
}
