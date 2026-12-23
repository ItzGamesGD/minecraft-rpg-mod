package dev.itzgamesgd.rpgmod.gear.smithing;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.data.Json;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * How one class's weapon grows, read from {@code data/rpgmod/smithing/<class>.json}. The number of steps is the highest
 * level, so the cap is changed in the file.
 *
 * <pre>{@code
 * {
 *   "cracked_attack": -2.0,          // attack while the weapon is cracked, instead of the level's
 *   "steps": [                       // the first step leads to +1
 *     { "attack": 1.0,               // attack added at this level in total, not on top of the level before
 *       "money": 50,
 *       "materials": { "iron_scrap": 5 } }
 *   ]
 * }
 * }</pre>
 */
public record SmithingTrack(double crackedAttack, List<Step> steps) {
    public record Step(double attack, int money, Map<String, Integer> materials) {
        public Step {
            materials = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(materials));
        }
    }

    public SmithingTrack {
        steps = List.copyOf(steps);
    }

    public int maxLevel() {
        return steps.size();
    }

    /** The step that leads from this level to the next. Only below {@link #maxLevel()}. */
    public Step next(int level) {
        return steps.get(level);
    }

    /** Attack the weapon adds. A level above the track, left over from a longer one, counts as its last. */
    public double attack(WeaponState weapon) {
        if (weapon.cracked()) return crackedAttack;
        return weapon.level() == 0 ? 0 : steps.get(Math.min(weapon.level(), maxLevel()) - 1).attack();
    }

    /** Reads a track. Throws {@link IllegalArgumentException} with a readable reason. */
    public static SmithingTrack parse(JsonElement element) {
        if (!element.isJsonObject()) throw new IllegalArgumentException("not a JSON object");
        JsonObject json = element.getAsJsonObject();
        double cracked = number(json, "cracked_attack");
        if (cracked >= 0) throw new IllegalArgumentException("cracked_attack must be below 0");
        if (!json.has("steps") || !json.get("steps").isJsonArray()) throw new IllegalArgumentException("steps must be a list");
        JsonArray array = json.getAsJsonArray("steps");
        if (array.isEmpty()) throw new IllegalArgumentException("steps must not be empty");
        List<Step> steps = new ArrayList<>();
        double before = 0;
        for (JsonElement entry : array) {
            String where = "step " + (steps.size() + 1) + ": ";
            if (!entry.isJsonObject()) throw new IllegalArgumentException(where + "not an object");
            JsonObject step = entry.getAsJsonObject();
            double attack = number(step, "attack");
            if (attack <= before) throw new IllegalArgumentException(where + "attack must be higher than the step before");
            before = attack;
            if (!step.has("money")) throw new IllegalArgumentException(where + "money is missing");
            int money = Json.integer(step.get("money"), where + "money");
            if (money < 0) throw new IllegalArgumentException(where + "money must not be negative");
            if (!step.has("materials") || !step.get("materials").isJsonObject()) {
                throw new IllegalArgumentException(where + "materials must be an object of id and count");
            }
            Map<String, Integer> materials = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> material : step.getAsJsonObject("materials").entrySet()) {
                int count = Json.integer(material.getValue(), where + material.getKey());
                if (count < 1) throw new IllegalArgumentException(where + material.getKey() + " must be at least 1");
                materials.put(material.getKey(), count);
            }
            steps.add(new Step(attack, money, materials));
        }
        return new SmithingTrack(cracked, steps);
    }

    private static double number(JsonObject json, String field) {
        if (!json.has(field) || !json.get(field).isJsonPrimitive()) throw new IllegalArgumentException(field + " is missing");
        return json.get(field).getAsDouble();
    }
}
