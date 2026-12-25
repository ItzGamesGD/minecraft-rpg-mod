package dev.itzgamesgd.rpgmod.waypoint;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.data.Json;
import java.util.List;

/**
 * A place to travel to and from, read from {@code data/rpgmod/waypoints/<id>.json}.
 *
 * <pre>{@code
 * {
 *   "order": 1,                       // in the list
 *   "name": "waypoint.rpgmod.kingdom",
 *   "place": "plains_town",           // a place slot of the region layout
 *   "offset": [0, 20],                // x and z in the structure's own plan: north up, front south
 *   "yaw": 180                        // which way whoever arrives looks, in the plan; they stand two steps ahead of it
 * }
 * }</pre>
 */
public record Waypoint(int order, String name, String place, int dx, int dz, float yaw) {
    static Waypoint parse(JsonElement element) {
        Fields fields = Fields.of(element, "waypoint");
        List<JsonElement> offset = fields.list("offset");
        if (offset.size() != 2) throw new IllegalArgumentException("offset must be [x, z]");
        Waypoint waypoint = new Waypoint(fields.whole("order", 0, 100_000), fields.text("name"), fields.text("place"),
                Json.integer(offset.get(0), "offset x"), Json.integer(offset.get(1), "offset z"), (float) fields.number("yaw", -360, 360));
        fields.end();
        return waypoint;
    }
}
