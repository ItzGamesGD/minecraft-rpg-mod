package dev.itzgamesgd.rpgmod.gear.rune;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.resources.Identifier;

/**
 * One rune of one grade, read from {@code data/rpgmod/runes/<id>.json}:
 *
 * <pre>{@code
 * {
 *   "name": "rune.rpgmod.fire_1",
 *   "icon": "rpgmod:rune_fire_1",            // a sprite of 16 x 16
 *   "grade": 1,
 *   "looks": "fire",                         // optional: which pictures the player's blows have (decision 0087)
 *   "merges_into": "fire_2",                 // what two of it become; none for the highest
 *   "classes": {
 *     "swordsman": {
 *       "weapon": "rpgmod:swordsman_sword_fire_1", // the item model the class weapon takes on
 *       "skills": [ "rpgmod:fire_thrust_1", "rpgmod:fire_ring_1" ] // for the slots, in their order
 *     }
 *   }
 * }
 * }</pre>
 */
public record Rune(String name, Identifier icon, int grade, Optional<String> looks, Optional<String> mergesInto, Map<String, ForClass> classes) {
    public record ForClass(Identifier weapon, List<Identifier> skills) {
        public ForClass {
            skills = List.copyOf(skills);
        }
    }

    public Rune {
        classes = Map.copyOf(classes);
    }

    static Rune parse(JsonElement json) {
        Fields fields = Fields.of(json, "rune");
        JsonElement given = fields.get("classes");
        if (!given.isJsonObject() || given.getAsJsonObject().isEmpty()) throw new IllegalArgumentException(fields.at("classes") + " must name at least one class");
        Map<String, ForClass> classes = new TreeMap<>();
        given.getAsJsonObject().entrySet().forEach(entry -> {
            Fields each = Fields.of(entry.getValue(), fields.at("classes") + "." + entry.getKey());
            List<Identifier> skills = new ArrayList<>();
            each.list("skills").forEach(skill -> skills.add(Identifier.parse(skill.getAsString())));
            classes.put(entry.getKey(), new ForClass(Identifier.parse(each.text("weapon")), skills));
            each.end();
        });
        Rune rune = new Rune(fields.text("name"), Identifier.parse(fields.text("icon")), fields.whole("grade", 1, 100), fields.optionalText("looks"), fields.optionalText("merges_into"), classes);
        fields.end();
        return rune;
    }
}
