package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/**
 * What someone says and what can be answered, read from {@code data/rpgmod/dialogues/<id>.json}.
 *
 * <pre>{@code
 * {
 *   "text": ["dialogue.rpgmod.royal_smith.hello", "..."],   // translation keys; one is picked each time
 *   "options": [
 *     {"label": "...", "action": "rpgmod:smithing"},         // does something, see core.interact
 *     {"label": "...", "say": "dialogue.rpgmod.x.road"}      // only gets this answer
 *   ]
 * }
 * }</pre>
 */
public record Dialogue(List<String> text, List<Option> options) {
    /** Exactly one of {@code action} and {@code say} is there. */
    public record Option(String label, Optional<Identifier> action, Optional<String> say) {
    }

    public Dialogue {
        text = List.copyOf(text);
        options = List.copyOf(options);
    }

    static Dialogue parse(JsonElement element) {
        if (!element.isJsonObject()) throw new IllegalArgumentException("not a JSON object");
        JsonObject json = element.getAsJsonObject();
        if (!json.has("text")) throw new IllegalArgumentException("text is missing");
        List<String> text = new ArrayList<>();
        if (json.get("text").isJsonArray()) json.getAsJsonArray("text").forEach(t -> text.add(t.getAsString()));
        else text.add(json.get("text").getAsString());
        if (text.isEmpty()) throw new IllegalArgumentException("text must not be empty");
        List<Option> options = new ArrayList<>();
        if (json.has("options")) {
            for (JsonElement entry : json.getAsJsonArray("options")) {
                JsonObject option = entry.getAsJsonObject();
                if (!option.has("label") || option.has("action") == option.has("say")) {
                    throw new IllegalArgumentException("an option needs a label and either action or say");
                }
                options.add(new Option(option.get("label").getAsString(),
                        option.has("action") ? Optional.of(Identifier.parse(option.get("action").getAsString())) : Optional.empty(),
                        option.has("say") ? Optional.of(option.get("say").getAsString()) : Optional.empty()));
            }
        }
        return new Dialogue(text, options);
    }
}
