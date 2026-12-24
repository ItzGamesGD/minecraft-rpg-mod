package dev.itzgamesgd.rpgmod.combat.mob;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.data.Json;

/**
 * How a mob strikes, read from {@code data/rpgmod/mobs/<mob>.json} (decision 0034):
 * {@code {"strike_ticks": 9, "swing_ticks": 22, "reach": 1.7}}.
 *
 * @param strike ticks from the warning until the blow
 * @param swing  ticks until the swing is over; what is left after the blow is the opening to hit back
 * @param reach  how far from its middle the blow lands, in blocks
 */
public record AttackPattern(int strike, int swing, double reach) {
    static final AttackPattern FALLBACK = new AttackPattern(9, 22, 1.7);

    static AttackPattern parse(JsonElement element) {
        if (!element.isJsonObject()) throw new IllegalArgumentException("not a JSON object");
        JsonObject json = element.getAsJsonObject();
        for (String field : new String[] {"strike_ticks", "swing_ticks", "reach"}) {
            if (!json.has(field)) throw new IllegalArgumentException(field + " is missing");
        }
        AttackPattern pattern = new AttackPattern(Json.integer(json.get("strike_ticks"), "strike_ticks"),
                Json.integer(json.get("swing_ticks"), "swing_ticks"), json.get("reach").getAsDouble());
        // Shorter than this nobody can read it.
        if (pattern.strike < 6) throw new IllegalArgumentException("strike_ticks must be at least 6");
        if (pattern.swing <= pattern.strike || pattern.swing > 200) throw new IllegalArgumentException("swing_ticks must be above strike_ticks and at most 200");
        if (!(pattern.reach > 0.5 && pattern.reach <= 8)) throw new IllegalArgumentException("reach must be above 0.5 and at most 8");
        return pattern;
    }
}
