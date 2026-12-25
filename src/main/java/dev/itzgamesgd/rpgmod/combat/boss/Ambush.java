package dev.itzgamesgd.rpgmod.combat.boss;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.data.Json;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.resources.Identifier;

/**
 * Someone who lies in wait at a road and cannot be beaten yet, read from {@code data/rpgmod/ambushes/<id>.json}
 * (decision 0067). A stage of a quest says when: it waits for {@code rpgmod:ambushed} with this file's name.
 *
 * <pre>{@code
 * {
 *   "boss": "rpgmod:bandit_chief",          // who; how they fight is in bosses
 *   "trail": "forest_road", "at": 640,      // from here on along this road
 *   "men": {"mob": "rpgmod:bandit", "count": 2},   // they only stand in the way back
 *   "seconds": 22,                          // how long the fight goes on, if the player does not fall before
 *   "stops": "ambush.rpgmod.x.stops",       // what the boss says first
 *   "wins": ["...", "..."],                 // and once the sword is gone
 *   "rescue": {                             // who comes, and where the player wakes
 *     "npc": "city_guard", "shouts": "...",
 *     "place": "plains_town", "offset": [4, 93], "yaw": 180
 *   }
 * }
 * }</pre>
 */
public record Ambush(Identifier boss, String trail, int at, Identifier men, int count, int seconds, String stops, List<String> wins, Rescue rescue) {
    /** @param dx where the player wakes, in the structure's own plan: north up, front south */
    public record Rescue(String npc, String shouts, String place, int dx, int dz, int yaw) {
    }

    public static Ambush parse(JsonElement element) {
        Fields fields = Fields.of(element, "ambush");
        if (!(fields.get("men") instanceof JsonObject)) throw new IllegalArgumentException("men must be an object");
        Fields men = Fields.of(fields.get("men"), "men");
        Fields rescue = Fields.of(fields.get("rescue"), "rescue");
        List<JsonElement> offset = rescue.list("offset");
        if (offset.size() != 2) throw new IllegalArgumentException("rescue.offset must be [x, z]");
        List<String> wins = fields.list("wins").stream().map(JsonElement::getAsString).toList();
        if (wins.isEmpty()) throw new IllegalArgumentException("wins must say something");
        Ambush ambush = new Ambush(Identifier.parse(fields.text("boss")), fields.text("trail"), fields.whole("at", 0, 100_000),
                Identifier.parse(men.text("mob")), men.whole("count", 0, 6), fields.whole("seconds", 1, 120), fields.text("stops"), wins,
                new Rescue(rescue.text("npc"), rescue.text("shouts"), rescue.text("place"), Json.integer(offset.get(0), "offset x"),
                        Json.integer(offset.get(1), "offset z"), rescue.whole("yaw", -180, 180)));
        men.end();
        rescue.end();
        fields.end();
        return ambush;
    }

    /** Every text there is to say, for whoever checks them. */
    public List<String> texts() {
        return Stream.concat(Stream.of(stops, rescue.shouts()), wins.stream()).toList();
    }

    Optional<Bosses.Kind> kind() {
        return Bosses.kind(boss);
    }
}
