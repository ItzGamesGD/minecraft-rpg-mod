package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.data.Json;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/**
 * Someone who stands at a place, read from {@code data/rpgmod/npcs/<id>.json}.
 *
 * <pre>{@code
 * {
 *   "name": "npc.rpgmod.royal_smith",
 *   "place": "plains_town",       // a place slot of the region layout
 *   "offset": [-50, -6],          // x and z in the structure's own plan: north up, front south
 *   "yaw": -90,                   // which way it faces in the plan
 *   "floor": {"ground": [0, -20], "up": 18},   // optional: the floor of a building, see Floor; without it, under the open sky
 *   "dialogue": "royal_smith",    // a file under data/rpgmod/dialogues/
 *   "skin": "royal_smith",        // a picture under textures/entity/npc/; without it, the game's default figure
 *   "hand": "minecraft:mace",     // what it holds, if anything
 *   "says": ["say.rpgmod.x"],     // what it says to whoever comes by, see Line; optional
 *   "when": {"type": "rpgmod:unlocked", "unlock": "x"}   // optional: only there while someone around knows them (decision 0071), see Rules
 * }
 * }</pre>
 */
public record NpcDefinition(String name, String place, int dx, int dz, float yaw, Optional<Floor> floor, Identifier dialogue,
                            Optional<String> skin, Optional<Identifier> hand, List<Line> says, Optional<Condition> when) {
    static NpcDefinition parse(JsonElement element) {
        if (!element.isJsonObject()) throw new IllegalArgumentException("not a JSON object");
        JsonObject json = element.getAsJsonObject();
        for (String field : new String[] {"name", "place", "offset", "dialogue"}) {
            if (!json.has(field)) throw new IllegalArgumentException(field + " is missing");
        }
        JsonElement offset = json.get("offset");
        if (!offset.isJsonArray() || offset.getAsJsonArray().size() != 2) throw new IllegalArgumentException("offset must be [x, z]");
        JsonArray xz = offset.getAsJsonArray();
        String dialogue = json.get("dialogue").getAsString();
        return new NpcDefinition(json.get("name").getAsString(), json.get("place").getAsString(),
                Json.integer(xz.get(0), "offset x"), Json.integer(xz.get(1), "offset z"),
                json.has("yaw") ? json.get("yaw").getAsFloat() : 0.0F,
                json.has("floor") ? Optional.of(Floor.parse(json.get("floor"), "floor")) : Optional.empty(),
                Identifier.fromNamespaceAndPath("rpgmod", dialogue),
                json.has("skin") ? Optional.of(json.get("skin").getAsString()) : Optional.empty(),
                json.has("hand") ? Optional.of(Identifier.parse(json.get("hand").getAsString())) : Optional.empty(), says(json),
                json.has("when") ? Optional.of(Rules.condition(json.get("when"), "when")) : Optional.empty());
    }

    private static List<Line> says(JsonObject json) {
        if (!json.has("says")) return List.of();
        List<Line> says = Line.parse(json.getAsJsonArray("says").asList(), "says");
        // Someone with a post does not turn away from it.
        if (says.stream().anyMatch(line -> line.toward().isPresent())) throw new IllegalArgumentException("only townsfolk point somewhere");
        return says;
    }
}
