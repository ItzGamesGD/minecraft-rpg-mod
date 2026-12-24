package dev.itzgamesgd.rpgmod.quest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.data.Json;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Things to do one after the other and what comes of it, read from {@code data/rpgmod/quests/<id>.json}
 * (decision 0036).
 *
 * <pre>{@code
 * {
 *   "category": "main",
 *   "order": 10,                                         // main quests come one after the other, lowest first
 *   "name": "quest.rpgmod.first_road",
 *   "stages": [
 *     { "text": "quest.rpgmod.first_road.farmer",        // the line on the screen, a translation key
 *       "target": {"npc": "village_farmer"},             // where the arrow points, see Target
 *       "event": "rpgmod:delivered",                     // what the stage waits for, see KINDS
 *       "match": {"npc": "village_farmer", "material": "iron_scrap"},
 *       "count": 3,                                      // how many; only for kills and deliveries, 1 if left out
 *       "lines": {"ask": "...", "lacking": "...", "done": "..."},
 *       "unlock": "bandit_request",                      // optional: an unlock the player gets when the stage ends
 *       "again": "quest.rpgmod.bandit_chief.again" }     // optional, kills only: the line after a fight was lost
 *   ],
 *   "rewards": {"money": 100, "materials": {"iron_scrap": 5}}   // once, after the last stage
 * }
 * }</pre>
 */
public record Quest(int order, String name, List<Stage> stages, Rewards rewards) {
    static final String PLACE_ENTERED = "rpgmod:place_entered";
    static final String REGION_ENTERED = "rpgmod:region_entered";
    static final String TALKED_TO = "rpgmod:talked_to";
    static final String MOB_KILLED = "rpgmod:mob_killed";
    static final String DELIVERED = "rpgmod:delivered";
    /** The player has this unlock, whenever they got it. */
    static final String UNLOCKED = "rpgmod:unlocked";

    /** What the npc says when the stage is at them: before, when there is too little, and when it is done. */
    static final String ASK = "ask";
    static final String LACKING = "lacking";
    static final String DONE = "done";

    /** @param match exactly these fields  @param lines exactly these lines */
    private record Kind(Set<String> match, boolean counted, Set<String> lines) {
    }

    private static final Map<String, Kind> KINDS = Map.of(
            PLACE_ENTERED, new Kind(Set.of("place"), false, Set.of()),
            REGION_ENTERED, new Kind(Set.of("region"), false, Set.of()),
            TALKED_TO, new Kind(Set.of("npc"), false, Set.of(DONE)),
            // An entity type, or a tag of them with '#'.
            MOB_KILLED, new Kind(Set.of("mob"), true, Set.of()),
            DELIVERED, new Kind(Set.of("npc", "material"), true, Set.of(ASK, LACKING, DONE)),
            // The npc the stage points to says it while the player lacks it.
            UNLOCKED, new Kind(Set.of("unlock"), false, Set.of(ASK)));

    /** Where the arrow points: {@code "forest_village"}, {@code {"npc": "village_guard"}} or {@code {"trail": "forest_road", "at": 270}}. */
    public sealed interface Target {
        record Place(String id) implements Target {
        }

        record Npc(String id) implements Target {
        }

        record Trail(String id, int at) implements Target {
        }
    }

    public record Stage(String text, Target target, String event, Map<String, String> match, int count, Map<String, String> lines,
                        Optional<String> unlock, Optional<String> again) {
        public Stage {
            match = Map.copyOf(match);
            lines = Map.copyOf(lines);
        }

        /** Whether the stage waits for this, with this value in this field. */
        boolean waitsFor(String happened, String field, String value) {
            return event.equals(happened) && value.equals(match.get(field));
        }

        Optional<String> line(String which) {
            return Optional.ofNullable(lines.get(which));
        }
    }

    public record Rewards(int money, Map<String, Integer> materials) {
        static final Rewards NONE = new Rewards(0, Map.of());

        public Rewards {
            materials = Collections.unmodifiableMap(new LinkedHashMap<>(materials));
        }
    }

    public Quest {
        stages = List.copyOf(stages);
    }

    static Quest parse(JsonElement element) {
        JsonObject json = object(element, "the file");
        only(json, Set.of("category", "order", "name", "stages", "rewards"), "the file");
        String category = text(json, "category", "the file");
        // The others wait for a way to show and pick more than one quest.
        if (!category.equals("main")) throw new IllegalArgumentException("category " + category + " does not exist, only main");
        if (!json.has("order")) throw new IllegalArgumentException("the file needs order");
        if (!json.has("stages") || !json.get("stages").isJsonArray() || json.getAsJsonArray("stages").isEmpty()) {
            throw new IllegalArgumentException("stages must be a list with at least one stage");
        }
        List<Stage> stages = new ArrayList<>();
        for (JsonElement entry : json.getAsJsonArray("stages")) stages.add(stage(entry, "stage " + (stages.size() + 1)));
        return new Quest(Json.integer(json.get("order"), "order"), text(json, "name", "the file"), stages,
                json.has("rewards") ? rewards(object(json.get("rewards"), "rewards")) : Rewards.NONE);
    }

    private static Stage stage(JsonElement element, String where) {
        JsonObject json = object(element, where);
        only(json, Set.of("text", "target", "event", "match", "count", "lines", "unlock", "again"), where);
        String event = text(json, "event", where);
        Kind kind = KINDS.get(event);
        if (kind == null) throw new IllegalArgumentException(where + " waits for unknown event " + event);
        if (!kind.counted && json.has("count")) throw new IllegalArgumentException(where + ": " + event + " has no count");
        if (!event.equals(MOB_KILLED) && json.has("again")) throw new IllegalArgumentException(where + ": " + event + " cannot be lost, so it has no again");
        return new Stage(text(json, "text", where), target(json, where), event, exactly(json, "match", kind.match, where),
                json.has("count") ? positive(json.get("count"), where + ".count") : 1, exactly(json, "lines", kind.lines, where),
                json.has("unlock") ? Optional.of(text(json, "unlock", where)) : Optional.empty(),
                json.has("again") ? Optional.of(text(json, "again", where)) : Optional.empty());
    }

    private static Target target(JsonObject stage, String where) {
        if (!stage.has("target") || !stage.get("target").isJsonObject()) return new Target.Place(text(stage, "target", where));
        JsonObject json = stage.getAsJsonObject("target");
        where += ".target";
        if (json.has("npc")) {
            only(json, Set.of("npc"), where);
            return new Target.Npc(text(json, "npc", where));
        }
        only(json, Set.of("trail", "at"), where);
        if (!json.has("at")) throw new IllegalArgumentException(where + " needs at");
        return new Target.Trail(text(json, "trail", where), Json.integer(json.get("at"), where + ".at"));
    }

    private static Rewards rewards(JsonObject json) {
        only(json, Set.of("money", "materials"), "rewards");
        Map<String, Integer> materials = new LinkedHashMap<>();
        if (json.has("materials")) {
            object(json.get("materials"), "rewards.materials").entrySet()
                    .forEach(e -> materials.put(e.getKey(), positive(e.getValue(), "rewards.materials." + e.getKey())));
        }
        return new Rewards(json.has("money") ? positive(json.get("money"), "rewards.money") : 0, materials);
    }

    /** The texts of an object that has to have exactly these fields. A field nobody looks at would be a rule that does not hold. */
    private static Map<String, String> exactly(JsonObject json, String key, Set<String> fields, String where) {
        JsonObject inner = json.has(key) ? object(json.get(key), where + "." + key) : new JsonObject();
        if (!inner.keySet().equals(fields)) throw new IllegalArgumentException(where + "." + key + " must have exactly " + new TreeSet<>(fields));
        Map<String, String> read = new HashMap<>();
        fields.forEach(field -> read.put(field, text(inner, field, where + "." + key)));
        return read;
    }

    private static void only(JsonObject json, Set<String> known, String where) {
        for (String key : json.keySet()) {
            if (!known.contains(key)) throw new IllegalArgumentException(where + " has unknown field " + key);
        }
    }

    private static int positive(JsonElement value, String where) {
        int number = Json.integer(value, where);
        if (number < 1) throw new IllegalArgumentException(where + " must be at least 1");
        return number;
    }

    private static JsonObject object(JsonElement element, String where) {
        if (!element.isJsonObject()) throw new IllegalArgumentException(where + " is not a JSON object");
        return element.getAsJsonObject();
    }

    private static String text(JsonObject json, String key, String where) {
        if (!json.has(key) || !json.get(key).isJsonPrimitive() || json.get(key).getAsString().isBlank()) {
            throw new IllegalArgumentException(where + " needs " + key);
        }
        return json.get(key).getAsString();
    }
}
