package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/**
 * What can be seen of the story at one spot of the world while it is so (decision 0081), read from
 * {@code data/rpgmod/sights/<id>.json}. It is each player's own: only whoever has come that far sees it, and it comes
 * and goes when they do not look.
 *
 * <pre>{@code
 * {
 *   "place": "forest_village", "ground": [0, 22],     // in the plan of what is built there; everything on the level of that spot,
 *                                                     // or on the ground where it stands if left out
 *   "trail": "forest_road", "at": 566, "side": 6,     // or beside a road, near there wherever the ground allows it; then the plan
 *                                                     // is as if the road ran north from there
 *   "when": {"type": "rpgmod:story", "from": "undercroft.wake", "until": "merchant_road.ask"},   // see Rules
 *   "things": [
 *     {"prop": "cart", "at": [3, -20], "yaw": 180, "up": 0, "when": {...}},     // a file of props
 *     {"horse": "brown", "at": [3, -23.3], "yaw": 180},
 *     {"text": "sight.rpgmod.x", "at": [5, -20], "yaw": 180, "up": 1.4, "size": 0.5}         // written on a board there
 *   ],
 *   "people": {
 *     "merchant": {
 *       "name": "npc.rpgmod.merchant",                // shown above the head and when speaking, or
 *       "who": "sight.rpgmod.who.villager",           // only when speaking
 *       "at": [1, -18], "yaw": 180, "skin": "merchant", "hand": "...", "shield": true, "child": false,
 *       "up": 0.5, "sits": true,                      // on something of that height
 *       "pose": "crouches", "when": {...},
 *       "stays": true,                                // even while the place is fought for
 *       "does": [{"go": [1, -30]}, {"wait": 40}],     // over and over, see Act
 *       "meets": {"within": 8, "when": {...}, "does": [...]},        // once, when the player is that near and looks (and it is so)
 *       "says": ["say.rpgmod.x"]                      // when spoken to, see Line
 *     }
 *   },
 *   "carts": {                                      // go along a road, over and over
 *     "baker": {"trail": "forest_road", "from": 480, "to": 660, "speed": 0.1, "side": 1, "props": ["cart"], "horse": "brown", "skin": "...", "who": "...", "says": [...]}
 *   }
 * }
 * }</pre>
 */
record Sight(Where where, Optional<Condition> when, List<Thing> things, Map<String, Person> people, Map<String, Traveller> carts) {
    /** One of a place, a road, or nothing if there are only carts. */
    record Where(Optional<String> place, Optional<Act.Spot> ground, Optional<Beside> road) {
    }

    /** @param side blocks to the right of whoever goes along the road, or to the left if negative */
    record Beside(String trail, int at, int side) {
    }

    /** Something put together, a horse or words: one of the three. */
    record Thing(Optional<Identifier> prop, Optional<String> horse, Optional<String> text, double size, Act.Spot at, double up, float yaw, Optional<Condition> when) {
    }

    record Person(Optional<String> name, Optional<String> who, Act.Spot at, double up, float yaw, boolean sits, Act.Pose pose, String skin, Optional<Identifier> hand, boolean shield, boolean child,
                  Optional<Condition> when, boolean stays, List<Act> does, Optional<Meeting> meets, List<Line> says) {
    }

    record Meeting(double within, Optional<Condition> when, List<Act> does) {
    }

    /** Somebody with a cart who goes from one end of a stretch of road to the other, and then again. */
    record Traveller(String trail, int from, int to, double speed, double side, List<Identifier> props, String horse, String skin, Optional<String> who, List<Line> says) {
    }

    static Sight parse(JsonElement element) {
        Fields fields = Fields.of(element, "sight");
        if (fields.has("place") && fields.has("trail")) throw new IllegalArgumentException("a sight is either at a place or beside a trail");
        Optional<Beside> road = fields.has("trail") ? Optional.of(new Beside(fields.text("trail"), fields.whole("at", 0, 100000), fields.whole("side", -32, 32))) : Optional.empty();
        Where where = new Where(fields.optionalText("place"), fields.has("ground") ? Optional.of(Act.Spot.parse(fields.get("ground"), "ground")) : Optional.empty(), road);
        List<Thing> things = new ArrayList<>();
        if (fields.has("things")) for (JsonElement one : fields.list("things")) things.add(thing(Fields.of(one, "things[" + things.size() + "]")));
        Sight sight = new Sight(where, when(fields), List.copyOf(things), all(fields, "people", Sight::person), all(fields, "carts", Sight::traveller));
        fields.end();
        if (where.place.isEmpty() && road.isEmpty() && (!things.isEmpty() || !sight.people.isEmpty())) throw new IllegalArgumentException("a sight needs a place or a trail");
        if (things.isEmpty() && sight.people.isEmpty() && sight.carts.isEmpty()) throw new IllegalArgumentException("a sight needs something to be seen");
        return sight;
    }

    private interface Parser<T> {
        T parse(Fields fields);
    }

    private static <T> Map<String, T> all(Fields fields, String field, Parser<T> parser) {
        Map<String, T> all = new LinkedHashMap<>();
        if (!fields.has(field)) return all;
        if (!(fields.get(field) instanceof JsonObject entries) || entries.isEmpty()) throw new IllegalArgumentException(field + " must be an object with something in it");
        entries.entrySet().forEach(entry -> all.put(entry.getKey(), parser.parse(Fields.of(entry.getValue(), entry.getKey()))));
        return all;
    }

    static Optional<Condition> when(Fields fields) {
        return fields.has("when") ? Optional.of(Rules.condition(fields.get("when"), fields.at("when"))) : Optional.empty();
    }

    private static boolean yes(Fields fields, String field) {
        return fields.has(field) && fields.get(field).getAsBoolean();
    }

    private static float yaw(Fields fields) {
        return fields.has("yaw") ? (float) fields.number("yaw", -360, 360) : 0;
    }

    private static double up(Fields fields) {
        return fields.has("up") ? fields.number("up", -2, 32) : 0;
    }

    private static Thing thing(Fields fields) {
        Optional<Identifier> prop = fields.optionalText("prop").map(RpgIds::id);
        Optional<String> horse = fields.optionalText("horse"), text = fields.optionalText("text");
        if (prop.stream().count() + horse.stream().count() + text.stream().count() != 1) throw new IllegalArgumentException(fields.at("prop") + ", horse or text is needed, and only one of them");
        Thing thing = new Thing(prop, horse, text, fields.has("size") ? fields.number("size", 0.1, 8) : 1, Act.Spot.parse(fields.get("at"), fields.at("at")), up(fields), yaw(fields), when(fields));
        fields.end();
        return thing;
    }

    private static Person person(Fields fields) {
        Optional<Meeting> meets = Optional.empty();
        if (fields.has("meets")) {
            Fields meeting = Fields.of(fields.get("meets"), fields.at("meets"));
            meets = Optional.of(new Meeting(meeting.number("within", 1, 48), when(meeting), Act.parse(meeting.list("does"), meeting.at("does"))));
            meeting.end();
        }
        Person person = new Person(fields.optionalText("name"), fields.optionalText("who"), Act.Spot.parse(fields.get("at"), fields.at("at")), up(fields), yaw(fields), yes(fields, "sits"),
                fields.has("pose") ? Act.Pose.parse(fields.text("pose"), fields.at("pose")) : Act.Pose.STANDS, fields.text("skin"), fields.optionalText("hand").map(Identifier::parse),
                yes(fields, "shield"), yes(fields, "child"), when(fields), yes(fields, "stays"), fields.has("does") ? Act.parse(fields.list("does"), fields.at("does")) : List.of(), meets, says(fields));
        fields.end();
        if (person.name.isPresent() && person.who.isPresent()) throw new IllegalArgumentException(fields.at("name") + " or who, not both");
        if (!person.says.isEmpty() && person.name.or(person::who).isEmpty()) throw new IllegalArgumentException(fields.at("who") + " is needed by someone who speaks");
        return person;
    }

    private static List<Line> says(Fields fields) {
        return fields.has("says") ? Line.parse(fields.list("says"), fields.at("says")) : List.of();
    }

    private static Traveller traveller(Fields fields) {
        Traveller traveller = new Traveller(fields.text("trail"), fields.whole("from", 0, 100000), fields.whole("to", 0, 100000), fields.has("speed") ? fields.number("speed", 0.02, 0.3) : 0.1,
                fields.has("side") ? fields.number("side", -4, 4) : 0, fields.list("props").stream().map(prop -> RpgIds.id(prop.getAsString())).toList(), fields.text("horse"), fields.text("skin"),
                fields.optionalText("who"), says(fields));
        fields.end();
        if (!traveller.says.isEmpty() && traveller.who.isEmpty()) throw new IllegalArgumentException(fields.at("who") + " is needed by someone who speaks");
        if (Math.abs(traveller.from - traveller.to) < 16) throw new IllegalArgumentException(fields.at("from") + " and to are too near each other");
        return traveller;
    }

    void check(Consumer<String> problem) {
        when.ifPresent(condition -> condition.check(problem));
        for (Thing thing : things) {
            thing.prop.filter(prop -> !DataFolders.has("props", prop)).ifPresent(prop -> problem.accept("shows unknown prop " + prop));
            thing.horse.ifPresent(horse -> horse(horse, problem));
            thing.when.ifPresent(condition -> condition.check(problem));
        }
        people.forEach((name, person) -> {
            Consumer<String> theirs = text -> problem.accept(name + " " + text);
            person.when.ifPresent(condition -> condition.check(theirs));
            person.hand.filter(item -> !BuiltInRegistries.ITEM.containsKey(item)).ifPresent(item -> theirs.accept("holds unknown item " + item));
            Act.check(person.does, theirs);
            person.meets.ifPresent(meeting -> {
                meeting.when.ifPresent(condition -> condition.check(theirs));
                Act.check(meeting.does, theirs);
            });
            person.says.forEach(line -> line.check(theirs));
        });
        carts.forEach((name, cart) -> {
            cart.props.stream().filter(prop -> !DataFolders.has("props", prop)).forEach(prop -> problem.accept(name + " drives unknown prop " + prop));
            horse(cart.horse, text -> problem.accept(name + " " + text));
            cart.says.forEach(line -> line.check(text -> problem.accept(name + " " + text)));
        });
    }

    private static void horse(String color, Consumer<String> problem) {
        if (Shown.color(color).isEmpty()) problem.accept("has an unknown kind of horse, " + color);
    }
}
