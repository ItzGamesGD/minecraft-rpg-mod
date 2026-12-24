package dev.itzgamesgd.rpgmod.quest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Where to go next, one stage after the other, read from {@code data/rpgmod/quests/<id>.json} (decision 0034). It is
 * the shape decision 0018 gives quests, with only what guidance needs: no start, no counts, no rewards.
 *
 * <pre>{@code
 * {
 *   "category": "main",
 *   "stages": [
 *     { "text": "quest.rpgmod.first_road.village",       // the line on the screen, a translation key
 *       "target": "forest_village",                      // the place the arrow points to
 *       "event": "rpgmod:place_entered",                 // what ends the stage; or rpgmod:region_entered
 *       "match": { "place": "forest_village" } }         // and with which value; or "region"
 *   ]
 * }
 * }</pre>
 */
public record Guide(String category, List<Stage> stages) {
    /** Each event a stage can wait for, with the one field it is matched by. */
    static final Map<String, String> EVENTS = Map.of("rpgmod:place_entered", "place", "rpgmod:region_entered", "region");

    /** @param value what the event's field has to be */
    public record Stage(String text, String target, String event, String value) {
        boolean endsWith(String happened, String with) {
            return event.equals(happened) && value.equals(with);
        }
    }

    public Guide {
        stages = List.copyOf(stages);
    }

    static Guide parse(JsonElement element) {
        if (!element.isJsonObject()) throw new IllegalArgumentException("not a JSON object");
        JsonObject json = element.getAsJsonObject();
        if (!json.has("stages") || !json.get("stages").isJsonArray() || json.getAsJsonArray("stages").isEmpty()) {
            throw new IllegalArgumentException("stages must be a list with at least one stage");
        }
        List<Stage> stages = new ArrayList<>();
        for (JsonElement entry : json.getAsJsonArray("stages")) {
            String where = "stage " + (stages.size() + 1);
            if (!entry.isJsonObject()) throw new IllegalArgumentException(where + " is not a JSON object");
            JsonObject stage = entry.getAsJsonObject();
            String event = text(stage, "event", where);
            String field = EVENTS.get(event);
            if (field == null) throw new IllegalArgumentException(where + " waits for unknown event " + event);
            if (!stage.has("match") || !stage.get("match").isJsonObject()) throw new IllegalArgumentException(where + " needs match");
            JsonObject match = stage.getAsJsonObject("match");
            // A field nobody looks at would let the stage end too early.
            if (match.size() != 1) throw new IllegalArgumentException(where + ": match for " + event + " is only " + field);
            stages.add(new Stage(text(stage, "text", where), text(stage, "target", where), event, text(match, field, where + ".match")));
        }
        return new Guide(text(json, "category", "the file"), stages);
    }

    private static String text(JsonObject json, String key, String where) {
        if (!json.has(key) || !json.get(key).isJsonPrimitive() || json.get(key).getAsString().isBlank()) {
            throw new IllegalArgumentException(where + " needs " + key);
        }
        return json.get(key).getAsString();
    }
}
