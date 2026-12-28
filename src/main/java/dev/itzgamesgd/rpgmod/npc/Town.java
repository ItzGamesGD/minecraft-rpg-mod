package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/**
 * The people without a name who live at a place, read from {@code data/rpgmod/townsfolk/<id>.json} (decision 0061).
 *
 * <pre>{@code
 * {
 *   "place": "plains_town",
 *   "ground": [0, 34],                    // an open spot of the street; everyone stands on its level
 *   "greets": [{"type": "rpgmod:story", ...}],     // optional: what makes someone known here. Everyone waves at them once for each
 *   "people": {
 *     "baker": {
 *       "at": [15, 37], "yaw": 180,       // in the structure's own plan, like an npc's
 *       "up": 0.5, "sits": true,          // on a chair: how far above the street, and sitting
 *       "skin": "townsman", "hand": "minecraft:bread", "child": false,
 *       "who": "townsfolk.rpgmod.herbalist",       // optional: what stands above their words instead of the town's own word for its people
 *       "calls": {"type": "rpgmod:favor_open", ...},    // optional: they have something to ask of whoever comes by while it is so, see Caller
 *       "says": ["say.rpgmod.baker.0", {"text": ..., "when": ..., "toward": ...}]     // see Line
 *     },
 *     "walker": {"walk": [[3, 80], [3, 26]], "speed": 0.1, "skin": ...}   // there and back, or round if it ends where it starts
 *   }
 * }
 * }</pre>
 */
record Town(String place, Line.Spot ground, List<Condition> greets, Map<String, Person> people) {
    /**
     * @param walk   where they go; someone who stays has only their own spot in it
     * @param called what stands above their words, if not what everyone here is called
     * @param calls  when they have something to ask of whoever comes by
     */
    record Person(List<Line.Spot> walk, double speed, float yaw, double up, boolean sits, boolean child, String skin,
                  Optional<Identifier> hand, Optional<String> called, Optional<Condition> calls, List<Line> says) {
        boolean walks() {
            return walk.size() > 1;
        }

        private static Person parse(JsonElement element, String where) {
            Fields fields = Fields.of(element, where);
            if (fields.has("at") == fields.has("walk")) throw new IllegalArgumentException(where + " needs either at or walk");
            boolean walks = fields.has("walk");
            List<Line.Spot> way = walks ? fields.list("walk").stream().map(spot -> Line.Spot.parse(spot, fields.at("walk"))).toList()
                    : List.of(Line.Spot.parse(fields.get("at"), fields.at("at")));
            for (int i = 1; i < way.size(); i++) {
                if (way.get(i).equals(way.get(i - 1))) throw new IllegalArgumentException(fields.at("walk") + " stands still at " + way.get(i));
            }
            if (walks && way.size() < 2) throw new IllegalArgumentException(fields.at("walk") + " needs two spots or more");
            Person person = new Person(way, walks && fields.has("speed") ? fields.number("speed", 0.02, 0.3) : 0.09,
                    !walks && fields.has("yaw") ? (float) fields.number("yaw", -360, 360) : 0,
                    !walks && fields.has("up") ? fields.number("up", 0, 32) : 0, !walks && yes(fields, "sits"), yes(fields, "child"),
                    fields.text("skin"), fields.optionalText("hand").map(Identifier::parse), fields.optionalText("who"),
                    fields.has("calls") ? Optional.of(Rules.condition(fields.get("calls"), fields.at("calls"))) : Optional.empty(),
                    fields.has("says") ? Line.parse(fields.list("says"), fields.at("says")) : List.of());
            fields.end();
            return person;
        }

        private static boolean yes(Fields fields, String field) {
            return fields.has(field) && fields.get(field).getAsBoolean();
        }
    }

    static Town parse(JsonElement element) {
        Fields fields = Fields.of(element, "town");
        Map<String, Person> people = new LinkedHashMap<>();
        if (!(fields.get("people") instanceof JsonObject all) || all.isEmpty()) throw new IllegalArgumentException("people must be an object with someone in it");
        all.entrySet().forEach(person -> people.put(person.getKey(), Person.parse(person.getValue(), person.getKey())));
        List<Condition> greets = new ArrayList<>();
        if (fields.has("greets")) for (JsonElement condition : fields.list("greets")) greets.add(Rules.condition(condition, "greets[" + greets.size() + "]"));
        Town town = new Town(fields.text("place"), Line.Spot.parse(fields.get("ground"), "ground"), List.copyOf(greets), people);
        fields.end();
        return town;
    }
}
