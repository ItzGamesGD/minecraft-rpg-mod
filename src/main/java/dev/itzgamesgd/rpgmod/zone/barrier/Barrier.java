package dev.itzgamesgd.rpgmod.zone.barrier;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/**
 * One barrier, read from {@code data/rpgmod/barriers/<id>.json} (decision 0039):
 *
 * <pre>{@code
 * {
 *   "regions": ["desert", "winter"],      // what it keeps a player out of
 *   "unlock": "bandit_chief_down",        // the player's unlock that opens it
 *   "opens_on_kill": "rpgmod:bandit_chief", // optional: killing this gives that unlock
 *   "message": "message.rpgmod.barrier.bandit_chief" // what a player at the barrier is told
 * }
 * }</pre>
 */
public record Barrier(List<String> regions, String unlock, Optional<Identifier> opensOnKill, String message) {
    static Barrier parse(JsonElement element) {
        if (!element.isJsonObject()) throw new IllegalArgumentException("not a JSON object");
        JsonObject json = element.getAsJsonObject();
        if (!(json.get("regions") instanceof JsonArray array) || array.isEmpty()) throw new IllegalArgumentException("regions must list at least one region");
        List<String> regions = new ArrayList<>();
        for (JsonElement region : array) regions.add(region.getAsString());
        Optional<Identifier> kill = Optional.empty();
        if (json.has("opens_on_kill")) {
            Identifier id = Identifier.tryParse(json.get("opens_on_kill").getAsString());
            if (id == null) throw new IllegalArgumentException("opens_on_kill is not an id");
            kill = Optional.of(id);
        }
        return new Barrier(List.copyOf(regions), text(json, "unlock"), kill, text(json, "message"));
    }

    private static String text(JsonObject json, String field) {
        if (!json.has(field) || json.get(field).getAsString().isBlank()) throw new IllegalArgumentException(field + " is missing");
        return json.get(field).getAsString();
    }
}
