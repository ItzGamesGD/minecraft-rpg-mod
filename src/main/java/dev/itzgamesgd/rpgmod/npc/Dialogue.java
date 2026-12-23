package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.Identifier;

/**
 * What someone says and what can be asked of them, read from {@code data/rpgmod/dialogues/<id>.json}:
 * {@code {"text": <translation key>, "options": [{"label": <key>, "action": <interaction id>}]}}. It is shown in the
 * game's own dialog window, with a button to leave.
 */
public record Dialogue(String text, List<Option> options) {
    public record Option(String label, Identifier action) {
    }

    public Dialogue {
        options = List.copyOf(options);
    }

    static Dialogue parse(JsonElement element) {
        if (!element.isJsonObject()) throw new IllegalArgumentException("not a JSON object");
        JsonObject json = element.getAsJsonObject();
        if (!json.has("text") || !json.has("options") || !json.get("options").isJsonArray()) {
            throw new IllegalArgumentException("text and a list of options are both needed");
        }
        List<Option> options = new ArrayList<>();
        for (JsonElement entry : json.getAsJsonArray("options")) {
            JsonObject option = entry.getAsJsonObject();
            if (!option.has("label") || !option.has("action")) throw new IllegalArgumentException("an option needs label and action");
            options.add(new Option(option.get("label").getAsString(), Identifier.parse(option.get("action").getAsString())));
        }
        if (options.isEmpty()) throw new IllegalArgumentException("options must not be empty");
        return new Dialogue(json.get("text").getAsString(), options);
    }
}
