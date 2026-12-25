package dev.itzgamesgd.rpgmod.combat.pack;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.Toughness;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.data.Json;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/**
 * A pack of mobs that holds a spot, read from {@code data/rpgmod/packs/<id>.json}. The spot is beside a road (decision
 * 0035) or in a place, such as a hunting ground (decision 0053):
 *
 * <pre>{@code
 * {
 *   "trail": "forest_road",                  // a road of the world's layout
 *   "at": 175,                               // blocks along it
 *   "side": 6,                               // blocks right of it, or left if negative
 *                                            // or, instead of these three:
 *   "place": "forest_hunting",               // a place slot of the layout
 *   "offset": [0, -20],                      // x and z in the structure's own plan: north up, front south
 *
 *   "spread": 4,                             // how far from that spot they stand and stroll
 *   "mobs": {"rpgmod:mossear_goblin": 3},    // who, and how many
 *   "tougher": {"health": 2, "damage": 1.3}, // optional: times what these mobs usually have
 *   "respawn_seconds": 180,                  // after the last one fell, the fallen come back
 *   "when": {"type": "..."}                  // optional: only for players of whom this is true
 * }
 * }</pre>
 *
 * @param members one entry for each mob
 * @param when    for everybody else they are not there, unless someone they are there for is around
 */
public record Pack(Spot spot, int spread, List<Identifier> members, Toughness toughness, int respawnSeconds, Optional<Condition> when) {
    private static final int MOST = 12;

    public sealed interface Spot {
    }

    public record Roadside(String trail, int at, int side) implements Spot {
        public Roadside {
            if (at < 0) throw new IllegalArgumentException("at must not be negative");
            if (Math.abs(side) > 32) throw new IllegalArgumentException("side must be in [-32, 32]");
        }
    }

    public record InPlace(String place, int dx, int dz) implements Spot {
    }

    public Pack {
        members = List.copyOf(members);
        if (spread < 1 || spread > 16) throw new IllegalArgumentException("spread must be in [1, 16]");
        if (members.isEmpty() || members.size() > MOST) throw new IllegalArgumentException("mobs must be 1 to " + MOST + " in all");
        if (respawnSeconds < 1) throw new IllegalArgumentException("respawn_seconds must be at least 1");
    }

    static Pack parse(JsonElement element) {
        Fields fields = Fields.of(element, "pack");
        List<Identifier> members = new ArrayList<>();
        if (!(fields.get("mobs") instanceof JsonObject mobs)) throw new IllegalArgumentException("mobs must be an object");
        for (Map.Entry<String, JsonElement> mob : mobs.entrySet()) {
            int count = Json.integer(mob.getValue(), mob.getKey());
            if (count < 1 || count > MOST) throw new IllegalArgumentException(mob.getKey() + " must be 1 to " + MOST);
            for (int i = 0; i < count; i++) members.add(Identifier.parse(mob.getKey()));
        }
        Optional<Condition> when = fields.has("when") ? Optional.of(Rules.condition(fields.get("when"), fields.at("when"))) : Optional.empty();
        Pack pack = new Pack(spot(fields), fields.whole("spread", 1, 16), members, Toughness.parse(fields), fields.whole("respawn_seconds", 1, 100_000), when);
        fields.end();
        return pack;
    }

    private static Spot spot(Fields fields) {
        if (!fields.has("place")) return new Roadside(fields.text("trail"), fields.whole("at", 0, 100_000), fields.whole("side", -32, 32));
        List<JsonElement> offset = fields.list("offset");
        if (offset.size() != 2) throw new IllegalArgumentException("offset must be [x, z]");
        return new InPlace(fields.text("place"), Json.integer(offset.get(0), "offset x"), Json.integer(offset.get(1), "offset z"));
    }
}
