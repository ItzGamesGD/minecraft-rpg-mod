package dev.itzgamesgd.rpgmod.combat.boss;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.combat.fight.Attack;
import dev.itzgamesgd.rpgmod.combat.fight.Blow;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.data.Json;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import dev.itzgamesgd.rpgmod.core.sound.Music;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/**
 * How a boss fights, read from {@code data/rpgmod/bosses/<boss>.json} (decision 0038):
 *
 * <pre>{@code
 * {
 *   "health": 400,
 *   "health_per_extra_player": 0.5,          // so much tougher for each player after the first
 *   "second_phase_at": 0.5,                  // of its health
 *   "arena": 14,                             // blocks around its spot that the fight stays in
 *   "weapon": "minecraft:iron_axe",          // optional: what it holds; "minecraft:air" if its model has a weapon already
 *   "music": "rpgmod:music.boss",            // optional: what is heard for as long as its bars are seen
 *   "sparring": true,                        // optional: it only teaches. Nothing hurts it or opens it, and it has no bars
 *   "keeps_off": 9,                          // optional: it would rather stay this far away and walk around whoever it fights
 *   "throws": "minecraft:amethyst_shard",    // optional: what it throws, if that is not what it holds
 *   "stones": {"count": 3, "lets": 0.2, "struck": 8, "freed": ["say..."]},   // optional, see Stones
 *   "groggy": {"full": 100, "parry": 25, "counter": 20, "ticks": 80, "damage_taken": 1.5},
 *   "attacks": {
 *     "sweep": {
 *       "weight": 3,                         // how often, against the others; 0 only as a "then"
 *       "phase": 1,                          // from which phase on; with stones, one more for each that is broken
 *       "from": 2,                           // optional: begins only when someone is at least this far away
 *       "range": 3.6,                        // and at most this far
 *       "again": 160,                        // optional: ticks before the same one may come again
 *       "rest": 20,                          // ticks before the next one, at least 1; at times a little more or less
 *       "then": "smash",                     // optional: what follows at once in the second phase
 *       "animation": "sweep", "strikes": [14], "length": 28, "shape": "arc", ...      // what it does, see combat.fight.Attack
 *     }
 *   },
 *   "site": {                                // optional: where it comes out by itself, see Site
 *     "place": "forest_clearing",
 *     "call_when": {"type": "rpgmod:unlocked", "unlock": "bandit_request"},     // see core.rule.Rules
 *     "beaten_when": {"type": "rpgmod:unlocked", "unlock": "bandit_chief_down"},
 *     "respawn_seconds": 600, "entrance": [-13, 0],
 *     "minions": {"mob": "rpgmod:bandit", "at_start": 2, "second_phase": 1}
 *   }
 * }
 * }</pre>
 */
public record BossPlan(double health, double healthPerExtraPlayer, double secondPhaseAt, int arena, Identifier weapon, Optional<Music> music, boolean sparring, Groggy groggy,
                       Map<String, Option> attacks, Optional<Site> site, double keepsOff, Optional<Identifier> thrown, Optional<Stones> stones) {
    /**
     * What keeps it fighting are stones in its body (decision 0093). They lie bare only while it is down; each is worth an
     * equal part of its health, and only one breaks each time. With the last of them it is no enemy any more.
     *
     * @param count  how many
     * @param lets   the share of a blow that gets through its magic while it stands
     * @param struck what a blow that reaches it from near adds to its gauge
     * @param freed  what it says once it is free of them, one line after another
     */
    public record Stones(int count, double lets, int struck, List<String> freed) {
        private static Stones parse(JsonObject json) {
            List<String> freed = new ArrayList<>();
            if (json.has("freed")) json.getAsJsonArray("freed").forEach(line -> freed.add(line.getAsString()));
            return new Stones(whole(json, "count", 1, 6), number(json, "lets", 0, 1), whole(json, "struck", 0, 1000), List.copyOf(freed));
        }
    }

    /**
     * Where the boss comes out by itself (decision 0040).
     *
     * @param place          a place of the world's layout; its middle is the middle of the fight
     * @param callWhen       holds for players the boss comes out for
     * @param beatenWhen     holds for players who have beaten it; the others do not wait for it to come back
     * @param respawnSeconds how long after it fell it stays away for those who have
     * @param entranceX      from the middle to where one comes in
     * @param comes          what it says to whoever it sees for the first time, and {@code falls} once it is beaten
     */
    public record Site(String place, Condition callWhen, Condition beatenWhen, int respawnSeconds, int entranceX, int entranceZ, Minions minions,
                       Optional<String> comes, Optional<String> falls) {
    }

    /** Who fights beside it at its own place: at the start, behind whoever came, and more in the second phase. */
    public record Minions(Identifier mob, int atStart, int secondPhase) {
    }

    /** The gauge: what an answer adds, how much fills it, and what it is worth once full. */
    public record Groggy(int full, int parry, int counter, int ticks, double damageTaken) {
    }

    /**
     * An attack, and when it is chosen.
     *
     * @param weight how often, against the others; 0 only as a {@code then}
     * @param phase  from which phase on
     * @param from   begins only when someone is at least this far away, and at most as far as {@code range}
     * @param again  ticks before the same one may come again
     * @param rest   ticks before the next one, more or less
     * @param then   what follows at once in the second phase
     */
    public record Option(Attack attack, int weight, int phase, double from, double range, int again, int rest, Optional<String> then) {
        private static Option parse(JsonElement element, String where) {
            Fields fields = Fields.of(element, where);
            double range = fields.number("range", 1, 32);
            Option option = new Option(Attack.parse(fields), fields.whole("weight", 0, 1000), fields.whole("phase", 1, 6), fields.has("from") ? fields.number("from", 0, range) : 0,
                    range, fields.has("again") ? fields.whole("again", 1, 1200) : 0, fields.whole("rest", 1, 200), fields.optionalText("then"));
            fields.end();
            return option;
        }
    }

    private static final Identifier AXE = Identifier.withDefaultNamespace("iron_axe");

    /** What a boss without a readable file does: next to nothing, but it stands and can be beaten. */
    static final BossPlan FALLBACK = new BossPlan(100, 0.5, 0.5, 14, AXE, Optional.empty(), false, new Groggy(100, 25, 20, 80, 1.5),
            Map.of("sweep", new Option(new Attack("sweep", 28, List.of(new Blow(14, 14, Optional.empty(), Blow.Shape.ARC, 3.8, 130, 0, 4, true, false, 0, 0)), List.of()),
                    1, 1, 0, 3.6, 0, 20, Optional.empty())), Optional.empty(), 0, Optional.empty(), Optional.empty());

    static BossPlan parse(JsonElement element) {
        if (!element.isJsonObject()) throw new IllegalArgumentException("not a JSON object");
        JsonObject json = element.getAsJsonObject();
        JsonObject g = object(json, "groggy");
        Groggy groggy = new Groggy(whole(g, "full", 1, 10000), whole(g, "parry", 0, 10000), whole(g, "counter", 0, 10000),
                whole(g, "ticks", 1, 400), number(g, "damage_taken", 1, 10));
        Map<String, Option> attacks = new LinkedHashMap<>();
        object(json, "attacks").entrySet().forEach(e -> attacks.put(e.getKey(), Option.parse(e.getValue(), "attack " + e.getKey())));
        if (attacks.values().stream().noneMatch(a -> a.weight > 0 && a.phase == 1)) throw new IllegalArgumentException("no attack to begin with");
        attacks.forEach((name, attack) -> attack.then.filter(next -> !attacks.containsKey(next)).ifPresent(next -> {
            throw new IllegalArgumentException("attack " + name + " leads to unknown " + next);
        }));
        for (String start : attacks.keySet()) {
            String at = start;
            for (int i = 0; at != null; i++) {
                if (i > attacks.size()) throw new IllegalArgumentException("attack " + start + " never ends");
                at = attacks.get(at).then.orElse(null);
            }
        }
        int phases = json.has("stones") ? whole(object(json, "stones"), "count", 1, 6) : 2;
        attacks.forEach((name, attack) -> {
            if (attack.phase > phases) throw new IllegalArgumentException("attack " + name + " waits for a phase that never comes");
        });
        return new BossPlan(number(json, "health", 1, 1024), number(json, "health_per_extra_player", 0, 10), number(json, "second_phase_at", 0, 1),
                whole(json, "arena", 4, 48), json.has("weapon") ? Identifier.parse(text(json, "weapon")) : AXE,
                json.has("music") ? Optional.of(Music.round(Identifier.parse(text(json, "music")))) : Optional.empty(),
                json.has("sparring") && json.get("sparring").getAsBoolean(), groggy, Map.copyOf(attacks), json.has("site") ? Optional.of(site(object(json, "site"))) : Optional.empty(),
                json.has("keeps_off") ? number(json, "keeps_off", 1, 24) : 0, json.has("throws") ? Optional.of(Identifier.parse(text(json, "throws"))) : Optional.empty(),
                json.has("stones") ? Optional.of(Stones.parse(object(json, "stones"))) : Optional.empty());
    }

    private static Site site(JsonObject json) {
        if (!(json.get("entrance") instanceof JsonArray entrance) || entrance.size() != 2) throw new IllegalArgumentException("site.entrance must be two numbers");
        int x = Json.integer(entrance.get(0), "site.entrance");
        int z = Json.integer(entrance.get(1), "site.entrance");
        if (Math.hypot(x, z) < 4) throw new IllegalArgumentException("site.entrance must be at least 4 blocks from the middle");
        JsonObject minions = object(json, "minions");
        Identifier mob = Identifier.tryParse(text(minions, "mob"));
        if (mob == null) throw new IllegalArgumentException("site.minions.mob is not an id");
        JsonObject says = json.has("says") ? object(json, "says") : new JsonObject();
        return new Site(text(json, "place"), condition(json, "call_when"), condition(json, "beaten_when"), whole(json, "respawn_seconds", 1, 86400), x, z,
                new Minions(mob, whole(minions, "at_start", 0, 8), whole(minions, "second_phase", 0, 8)),
                says.has("comes") ? Optional.of(text(says, "comes")) : Optional.empty(), says.has("falls") ? Optional.of(text(says, "falls")) : Optional.empty());
    }

    private static Condition condition(JsonObject json, String field) {
        return Rules.condition(object(json, field), "site." + field);
    }

    private static JsonObject object(JsonObject json, String field) {
        if (!(json.get(field) instanceof JsonObject found)) throw new IllegalArgumentException(field + " must be an object");
        return found;
    }

    private static String text(JsonObject json, String field) {
        if (!json.has(field)) throw new IllegalArgumentException(field + " is missing");
        return json.get(field).getAsString();
    }

    private static int whole(JsonObject json, String field, int least, int most) {
        if (!json.has(field)) throw new IllegalArgumentException(field + " is missing");
        int value = Json.integer(json.get(field), field);
        if (value < least || value > most) throw new IllegalArgumentException(field + " must be from " + least + " to " + most);
        return value;
    }

    private static double number(JsonObject json, String field, double least, double most) {
        if (!json.has(field)) throw new IllegalArgumentException(field + " is missing");
        double value = json.get(field).getAsDouble();
        if (!(value >= least && value <= most)) throw new IllegalArgumentException(field + " must be from " + least + " to " + most);
        return value;
    }
}
