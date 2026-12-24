package dev.itzgamesgd.rpgmod.combat.moves;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.data.Json;

/**
 * The numbers of the moves everyone has, read from {@code data/rpgmod/moves/<id>.json} (decision 0034). The file
 * {@code shared} is for everyone; a file named after a class takes its place for that class. Times are ticks.
 *
 * <pre>{@code
 * {
 *   "dodge": { "distance": 3.0, "invulnerable_ticks": 8, "cooldown_ticks": 16 },
 *   "counter": { "window_ticks": 30, "damage": 2.0, "stagger_ticks": 20 },
 *   "parry": { "window_ticks": 5, "miss_cooldown_ticks": 16, "stagger_ticks": 50, "damage_taken": 1.5 }
 * }
 * }</pre>
 */
public record MoveRules(Dodge dodge, Counter counter, Parry parry) {
    /** @param distance how far one slides, in blocks */
    public record Dodge(double distance, int invulnerableTicks, int cooldownTicks) {
    }

    /**
     * What a dodged blow opens.
     *
     * @param damage what the next blow's damage is multiplied by
     */
    public record Counter(int windowTicks, double damage, int staggerTicks) {
    }

    /**
     * @param windowTicks how long a raised guard turns a blow aside
     * @param damageTaken what the damage to a staggered attacker is multiplied by
     */
    public record Parry(int windowTicks, int missCooldownTicks, int staggerTicks, double damageTaken) {
    }

    /** What counts until the files are read, and if the shared one is broken. The same as the file; a test compares them. */
    static final MoveRules FALLBACK = new MoveRules(new Dodge(3.0, 8, 16), new Counter(30, 2.0, 20), new Parry(5, 16, 50, 1.5));

    static MoveRules parse(JsonElement element) {
        JsonObject json = object(element, "the file");
        JsonObject dodge = part(json, "dodge");
        JsonObject counter = part(json, "counter");
        JsonObject parry = part(json, "parry");
        return new MoveRules(
                new Dodge(number(dodge, "dodge.distance", 0.5, 8), ticks(dodge, "dodge.invulnerable_ticks", 40), ticks(dodge, "dodge.cooldown_ticks", 200)),
                new Counter(ticks(counter, "counter.window_ticks", 200), number(counter, "counter.damage", 1, 20), ticks(counter, "counter.stagger_ticks", 200)),
                new Parry(ticks(parry, "parry.window_ticks", 40), ticks(parry, "parry.miss_cooldown_ticks", 200), ticks(parry, "parry.stagger_ticks", 200),
                        number(parry, "parry.damage_taken", 1, 20)));
    }

    private static JsonObject object(JsonElement element, String where) {
        if (element == null || !element.isJsonObject()) throw new IllegalArgumentException(where + " must be a JSON object");
        return element.getAsJsonObject();
    }

    private static JsonObject part(JsonObject json, String key) {
        return object(json.get(key), key);
    }

    private static JsonElement field(JsonObject json, String path) {
        JsonElement value = json.get(path.substring(path.indexOf('.') + 1));
        if (value == null) throw new IllegalArgumentException(path + " is missing");
        return value;
    }

    private static int ticks(JsonObject json, String path, int most) {
        int value = Json.integer(field(json, path), path);
        if (value < 1 || value > most) throw new IllegalArgumentException(path + " must be from 1 to " + most + ", not " + value);
        return value;
    }

    private static double number(JsonObject json, String path, double least, double most) {
        double value = field(json, path).getAsDouble();
        if (!(value >= least && value <= most)) throw new IllegalArgumentException(path + " must be from " + least + " to " + most + ", not " + value);
        return value;
    }
}
