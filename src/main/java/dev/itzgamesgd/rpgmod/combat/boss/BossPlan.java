package dev.itzgamesgd.rpgmod.combat.boss;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.data.Json;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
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
 *   "sparring": true,                        // optional: it only teaches. Nothing hurts it or opens it, and it has no bars
 *   "groggy": {"full": 100, "parry": 25, "counter": 20, "ticks": 80, "damage_taken": 1.5},
 *   "attacks": {
 *     "sweep": {
 *       "animation": "sweep",                // sweep, double or smash
 *       "weight": 3,                         // how often, against the others; 0 only as a "then"
 *       "phase": 1,                          // from which phase on
 *       "range": 3.6,                        // begins when someone is this close
 *       "strikes": [14],                     // ticks at which a blow falls
 *       "length": 28,                        // ticks until it is over; what is left is the opening
 *       "rest": 20,                          // ticks before the next one, at least 1
 *       "damage": 5,
 *       "shape": "arc",                      // arc: in front; circle: on the ground, where the target stood; line: straight on from it, through the target
 *       "reach": 3.8,                        // of the arc from its middle, the circle's radius, or how long the line is
 *       "degrees": 130,                      // arc only
 *       "width": 2,                          // line only
 *       "parryable": true,                   // false: only a dodge or leaving helps
 *       "then": "smash"                      // optional: what follows at once in the second phase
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
public record BossPlan(double health, double healthPerExtraPlayer, double secondPhaseAt, int arena, Identifier weapon, boolean sparring, Groggy groggy,
                       Map<String, Attack> attacks, Optional<Site> site) {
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

    public enum Shape { ARC, CIRCLE, LINE }

    public record Attack(String animation, int weight, int phase, double range, List<Integer> strikes, int length, int rest, double damage,
                         Shape shape, double reach, double degrees, double width, boolean parryable, Optional<String> then) {
    }

    private static final Identifier AXE = Identifier.withDefaultNamespace("iron_axe");

    /** What a boss without a readable file does: next to nothing, but it stands and can be beaten. */
    static final BossPlan FALLBACK = new BossPlan(100, 0.5, 0.5, 14, AXE, false, new Groggy(100, 25, 20, 80, 1.5),
            Map.of("sweep", new Attack("sweep", 1, 1, 3.6, List.of(14), 28, 20, 4, Shape.ARC, 3.8, 130, 0, true, Optional.empty())), Optional.empty());

    private static final int LONGEST = 200;

    static BossPlan parse(JsonElement element) {
        if (!element.isJsonObject()) throw new IllegalArgumentException("not a JSON object");
        JsonObject json = element.getAsJsonObject();
        JsonObject g = object(json, "groggy");
        Groggy groggy = new Groggy(whole(g, "full", 1, 10000), whole(g, "parry", 0, 10000), whole(g, "counter", 0, 10000),
                whole(g, "ticks", 1, 400), number(g, "damage_taken", 1, 10));
        Map<String, Attack> attacks = new LinkedHashMap<>();
        object(json, "attacks").entrySet().forEach(e -> {
            try {
                attacks.put(e.getKey(), attack(e.getValue()));
            } catch (IllegalArgumentException problem) {
                throw new IllegalArgumentException("attack " + e.getKey() + ": " + problem.getMessage());
            }
        });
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
        return new BossPlan(number(json, "health", 1, 1024), number(json, "health_per_extra_player", 0, 10), number(json, "second_phase_at", 0, 1),
                whole(json, "arena", 4, 48), json.has("weapon") ? Identifier.parse(text(json, "weapon")) : AXE,
                json.has("sparring") && json.get("sparring").getAsBoolean(), groggy, Map.copyOf(attacks), json.has("site") ? Optional.of(site(object(json, "site"))) : Optional.empty());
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

    private static Attack attack(JsonElement element) {
        if (!element.isJsonObject()) throw new IllegalArgumentException("not a JSON object");
        JsonObject json = element.getAsJsonObject();
        if (!(json.get("strikes") instanceof JsonArray array) || array.isEmpty()) throw new IllegalArgumentException("strikes must list at least one tick");
        List<Integer> strikes = new ArrayList<>();
        for (JsonElement tick : array) strikes.add(Json.integer(tick, "strikes"));
        // Shorter than this nobody can read it.
        if (strikes.getFirst() < 6) throw new IllegalArgumentException("the first strike must be at tick 6 or later");
        for (int i = 1; i < strikes.size(); i++) {
            // Someone who was hit cannot be hit again any sooner.
            if (strikes.get(i) - strikes.get(i - 1) < 10) throw new IllegalArgumentException("strikes must be at least 10 ticks apart");
        }
        int length = whole(json, "length", 1, LONGEST);
        if (length <= strikes.getLast()) throw new IllegalArgumentException("length must be above the last strike");
        Shape shape = switch (text(json, "shape")) {
            case "arc" -> Shape.ARC;
            case "circle" -> Shape.CIRCLE;
            case "line" -> Shape.LINE;
            default -> throw new IllegalArgumentException("shape must be arc, circle or line");
        };
        String animation = text(json, "animation");
        if (!BossAction.ATTACKS.contains(animation)) throw new IllegalArgumentException("animation must be one of " + BossAction.ATTACKS);
        if (!json.has("parryable")) throw new IllegalArgumentException("parryable is missing");
        return new Attack(animation, whole(json, "weight", 0, 1000), whole(json, "phase", 1, 2), number(json, "range", 1, 32), List.copyOf(strikes), length,
                whole(json, "rest", 1, LONGEST), number(json, "damage", 0, 1000), shape, number(json, "reach", 0.5, 16),
                shape == Shape.ARC ? number(json, "degrees", 10, 360) : 360, shape == Shape.LINE ? number(json, "width", 0.5, 8) : 0, json.get("parryable").getAsBoolean(),
                json.has("then") ? Optional.of(text(json, "then")) : Optional.empty());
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
