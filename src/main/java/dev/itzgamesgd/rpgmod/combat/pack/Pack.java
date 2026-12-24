package dev.itzgamesgd.rpgmod.combat.pack;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.data.Json;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;

/**
 * A pack of mobs beside a road, read from {@code data/rpgmod/packs/<id>.json} (decision 0035):
 *
 * <pre>{@code
 * {
 *   "trail": "forest_road",                  // a road of the world's layout
 *   "at": 175,                               // blocks along it
 *   "side": 6,                               // blocks right of it, or left if negative
 *   "spread": 4,                             // how far from that spot they stand and stroll
 *   "mobs": {"rpgmod:mossear_goblin": 3},    // who, and how many
 *   "respawn_seconds": 180                   // after the last one fell, the fallen come back
 * }
 * }</pre>
 *
 * @param members one entry for each mob
 */
public record Pack(String trail, int at, int side, int spread, List<Identifier> members, int respawnSeconds) {
    private static final int MOST = 12;

    public Pack {
        members = List.copyOf(members);
        if (at < 0) throw new IllegalArgumentException("at must not be negative");
        if (Math.abs(side) > 32) throw new IllegalArgumentException("side must be in [-32, 32]");
        if (spread < 1 || spread > 16) throw new IllegalArgumentException("spread must be in [1, 16]");
        if (members.isEmpty() || members.size() > MOST) throw new IllegalArgumentException("mobs must be 1 to " + MOST + " in all");
        if (respawnSeconds < 1) throw new IllegalArgumentException("respawn_seconds must be at least 1");
    }

    static Pack parse(JsonElement element) {
        if (!element.isJsonObject()) throw new IllegalArgumentException("not a JSON object");
        JsonObject json = element.getAsJsonObject();
        for (String field : new String[] {"trail", "at", "side", "spread", "mobs", "respawn_seconds"}) {
            if (!json.has(field)) throw new IllegalArgumentException(field + " is missing");
        }
        List<Identifier> members = new ArrayList<>();
        for (Map.Entry<String, JsonElement> mob : json.getAsJsonObject("mobs").entrySet()) {
            int count = Json.integer(mob.getValue(), mob.getKey());
            if (count < 1 || count > MOST) throw new IllegalArgumentException(mob.getKey() + " must be 1 to " + MOST);
            for (int i = 0; i < count; i++) members.add(Identifier.parse(mob.getKey()));
        }
        return new Pack(json.get("trail").getAsString(), Json.integer(json.get("at"), "at"), Json.integer(json.get("side"), "side"),
                Json.integer(json.get("spread"), "spread"), members, Json.integer(json.get("respawn_seconds"), "respawn_seconds"));
    }
}
