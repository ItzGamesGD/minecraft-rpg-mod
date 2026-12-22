package dev.itzgamesgd.rpgmod.combat.e1;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;

/** Reads typed fields from a JSON object and collects every problem instead of stopping at the first. */
final class JsonFields {
    private final JsonObject object;
    private final String path;
    private final List<String> errors;

    JsonFields(JsonObject object, String path, List<String> errors) {
        this.object = object;
        this.path = path;
        this.errors = errors;
    }

    static JsonFields of(JsonElement element, String path, List<String> errors) {
        if (element == null || !element.isJsonObject()) {
            errors.add(path + ": must be a JSON object");
            return new JsonFields(new JsonObject(), path, errors);
        }
        return new JsonFields(element.getAsJsonObject(), path, errors);
    }

    String path() {
        return path;
    }

    List<String> errors() {
        return errors;
    }

    JsonFields object(String key) {
        return of(object.get(key), path + "." + key, errors);
    }

    boolean has(String key) {
        return object.has(key);
    }

    JsonArray array(String key) {
        JsonElement e = object.get(key);
        if (e == null || !e.isJsonArray()) {
            errors.add(path + "." + key + ": must be an array");
            return new JsonArray();
        }
        return e.getAsJsonArray();
    }

    String string(String key) {
        JsonElement e = object.get(key);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString() || e.getAsString().isBlank()) {
            errors.add(path + "." + key + ": must be a non-empty string");
            return "";
        }
        return e.getAsString();
    }

    String string(String key, String fallback) {
        return object.has(key) ? string(key) : fallback;
    }

    boolean bool(String key, boolean fallback) {
        JsonElement e = object.get(key);
        if (e == null) {
            return fallback;
        }
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isBoolean()) {
            errors.add(path + "." + key + ": must be true or false");
            return fallback;
        }
        return e.getAsBoolean();
    }

    double number(String key, double min, double max) {
        JsonElement e = object.get(key);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
            errors.add(path + "." + key + ": must be a number");
            return min;
        }
        double value = e.getAsDouble();
        if (!(value >= min && value <= max)) {
            errors.add(path + "." + key + ": " + value + " is outside " + min + ".." + max);
            return min;
        }
        return value;
    }

    double number(String key, double min, double max, double fallback) {
        return object.has(key) ? number(key, min, max) : fallback;
    }

    int ticks(String key, int min, int max) {
        double value = number(key, min, max);
        if (value != Math.rint(value)) {
            errors.add(path + "." + key + ": must be a whole number of ticks");
        }
        return (int) value;
    }

    int ticks(String key, int min, int max, int fallback) {
        return object.has(key) ? ticks(key, min, max) : fallback;
    }

    void error(String message) {
        errors.add(path + ": " + message);
    }
}
