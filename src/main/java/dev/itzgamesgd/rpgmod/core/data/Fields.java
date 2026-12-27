package dev.itzgamesgd.rpgmod.core.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Reads the fields of one JSON object strictly. Every message says where in the file the problem is, and {@link #end}
 * refuses fields nobody asked for: a misspelled one would otherwise be a rule that silently does not hold.
 */
public final class Fields {
    private final JsonObject json;
    private final String where;
    private final Set<String> read = new HashSet<>();

    private Fields(JsonObject json, String where) {
        this.json = json;
        this.where = where;
    }

    public static Fields of(JsonElement element, String where) {
        if (element == null || !element.isJsonObject()) throw new IllegalArgumentException(where + " is not a JSON object");
        return new Fields(element.getAsJsonObject(), where);
    }

    /** The place of a field, for messages. */
    public String at(String field) {
        return where + "." + field;
    }

    public boolean has(String field) {
        read.add(field);
        return json.has(field);
    }

    public JsonElement get(String field) {
        if (!has(field)) throw new IllegalArgumentException(where + " needs " + field);
        return json.get(field);
    }

    public String text(String field) {
        JsonElement value = get(field);
        if (!value.isJsonPrimitive() || value.getAsString().isBlank()) throw new IllegalArgumentException(at(field) + " must be a text");
        return value.getAsString();
    }

    public Optional<String> optionalText(String field) {
        return has(field) ? Optional.of(text(field)) : Optional.empty();
    }

    public int whole(String field, int least, int most) {
        int value = Json.integer(get(field), at(field));
        if (value < least || value > most) throw new IllegalArgumentException(at(field) + " must be from " + least + " to " + most);
        return value;
    }

    public double number(String field, double least, double most) {
        JsonElement value = get(field);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) throw new IllegalArgumentException(at(field) + " must be a number");
        double number = value.getAsDouble();
        if (!(number >= least && number <= most)) throw new IllegalArgumentException(at(field) + " must be from " + least + " to " + most);
        return number;
    }

    public boolean truth(String field) {
        JsonElement value = get(field);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) throw new IllegalArgumentException(at(field) + " must be true or false");
        return value.getAsBoolean();
    }

    /** The entries of a list; at least one. */
    public List<JsonElement> list(String field) {
        if (!(get(field) instanceof JsonArray array) || array.isEmpty()) throw new IllegalArgumentException(at(field) + " must be a list with at least one entry");
        List<JsonElement> entries = new ArrayList<>();
        array.forEach(entries::add);
        return entries;
    }

    /** Call it when everything has been read. */
    public void end() {
        for (String key : json.keySet()) {
            if (!read.contains(key)) throw new IllegalArgumentException(where + " has unknown field " + key);
        }
    }
}
