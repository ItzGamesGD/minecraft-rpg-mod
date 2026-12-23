package dev.itzgamesgd.rpgmod.combat.classes;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.data.Json;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * One class, read from {@code data/<namespace>/classes/<id>.json} (decision 0017). Plain Java, so the rules can be
 * unit tested without a game; the kit's items stay JSON here and become item stacks on the server
 * ({@link ClassChoice}).
 *
 * <pre>{@code
 * {
 *   "order": 1,                       // place on the selection screen
 *   "name": "class.rpgmod.swordsman", // translation key
 *   "selectable": true,               // false: listed, but not open yet
 *   "kit": {                          // given once, when the class is picked
 *     "weapon": { item stack },       // the class weapon, the main gear (DESIGN §1)
 *     "items": [ { item stack }, ... ]
 *   }
 * }
 * }</pre>
 *
 * Item stacks use the game's own item stack format ({@code id}, {@code count}, {@code components}).
 */
public record ClassDefinition(String id, int order, String name, boolean selectable, Optional<JsonObject> weapon,
                              List<JsonObject> items) {
    private static final Pattern ID = Pattern.compile("[a-z0-9_]+");

    public ClassDefinition {
        items = List.copyOf(items);
    }

    /** Reads one class file. Throws {@link IllegalArgumentException} with a readable reason. */
    public static ClassDefinition parse(String id, JsonElement element) {
        if (!ID.matcher(id).matches()) throw new IllegalArgumentException("class id '" + id + "' must be lower case letters, digits or _");
        if (element == null || !element.isJsonObject()) throw new IllegalArgumentException("class " + id + ": not a JSON object");
        JsonObject json = element.getAsJsonObject();
        int order = integer(json, id, "order");
        String name = json.has("name") ? json.get("name").getAsString() : "class.rpgmod." + id;
        boolean selectable = json.has("selectable") && json.get("selectable").getAsBoolean();
        Optional<JsonObject> weapon = Optional.empty();
        List<JsonObject> items = new ArrayList<>();
        if (json.has("kit")) {
            JsonObject kit = object(json.get("kit"), id, "kit");
            if (kit.has("weapon")) weapon = Optional.of(object(kit.get("weapon"), id, "kit.weapon"));
            if (kit.has("items")) {
                if (!kit.get("items").isJsonArray()) throw new IllegalArgumentException("class " + id + ": kit.items must be a list");
                JsonArray array = kit.getAsJsonArray("items");
                for (JsonElement item : array) items.add(object(item, id, "kit.items[]"));
            }
        }
        if (selectable && weapon.isEmpty()) {
            throw new IllegalArgumentException("class " + id + " is selectable but its kit has no weapon");
        }
        return new ClassDefinition(id, order, name, selectable, weapon, items);
    }

    private static int integer(JsonObject json, String id, String field) {
        if (!json.has(field) || !json.get(field).isJsonPrimitive()) {
            throw new IllegalArgumentException("class " + id + ": " + field + " is missing");
        }
        return Json.integer(json.get(field), "class " + id + ": " + field);
    }

    private static JsonObject object(JsonElement element, String id, String field) {
        if (element == null || !element.isJsonObject()) throw new IllegalArgumentException("class " + id + ": " + field + " must be an object");
        return element.getAsJsonObject();
    }
}
