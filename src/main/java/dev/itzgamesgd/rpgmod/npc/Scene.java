package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.data.Json;
import dev.itzgamesgd.rpgmod.core.interact.Saying;
import dev.itzgamesgd.rpgmod.core.item.Keepsakes;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/**
 * What one person of the story does around one player (decision 0057), read from {@code data/rpgmod/scenes/<id>.json}.
 * A quest's stage says which scene is on. Only that player sees the person.
 *
 * <pre>{@code
 * {
 *   "person": "young_man",                         // the skin in textures/entity/npc and the name npc.rpgmod.<person>
 *   "move": {"type": "come", ...},                 // see Move; with the same person as before they go on from where they are
 *   "brings": {"mobs": ["rpgmod:mossear_goblin"], "with": 0, "after": 30},   // optional: come after the player, so many ticks after the person
 *                                                  // turned up, or with "with" after that line of "there" has begun: they are told of first
 *   "first": ["say.rpgmod.young_man.thanks"],      // translation keys, said one after the other before someone who was there already goes on
 *   "moving": ["say.rpgmod.young_man.help"],       // on the way
 *   "waiting": [], "danger": [],                   // only for lead: while the player is behind, and with enemies ahead
 *   "there": [],                                   // once the person has arrived
 *   "talks": [{"when": {...}, "says": ["..."]}]    // optional: said in passing once the rest is said, see Moment (decision 0085)
 * }
 * }</pre>
 */
public record Scene(String person, Move move, Optional<Brings> brings, List<String> first, List<String> moving, List<String> waiting, List<String> danger, List<String> there, List<Moment> talks) {
    /** The way the person goes. */
    public sealed interface Move {
        /**
         * Turns up out of the player's sight, runs up to them and hides behind them: {@code {"type": "come", "far": 32,
         * "trail": "forest_road", "start": {"place": "forest_start", "blocks": 60}}}.
         *
         * @param far   how many blocks away
         * @param trail the road to come along when the player is on it; without it from anywhere
         * @param start only once the player is that far from the place
         */
        record Come(int far, Optional<String> trail, Optional<Start> start) implements Move {
        }

        /** Goes ahead along a road and waits for the player to keep up: {@code {"type": "lead", "trail": "forest_road", "to": 380}}. */
        record Lead(String trail, int to) implements Move {
        }

        /**
         * Runs to a spot in a place and stays there: {@code {"type": "go", "place": "forest_village", "at": [-4, -10], "yaw": 0}}.
         *
         * @param floor optional: up in a building instead of under the open sky
         */
        record Go(String place, Line.Spot at, float yaw, Optional<Floor> floor) implements Move {
        }

        /**
         * Goes about with the player and stands by them when they are attacked, but keeps out of the way of whoever is too
         * strong (decision 0085): {@code {"type": "along", "hand": "minecraft:iron_sword", "shield": true,
         * "stays": [{"place": "plains_town", "blocks": 100}], "joins": {"type": "rpgmod:near", ...}, "power": 1}}.
         *
         * @param hand    what they fight with; without it they do not fight
         * @param carries optional: a keepsake of the story in their other hand, instead of the shield
         * @param stays   they wait outside while the player is this near these places
         * @param joins   optional: where or when they turn up for the first time
         * @param power   how much harder than usual they strike; above 1 the light of the violet stone is on them
         */
        record Along(Optional<Identifier> hand, boolean shield, Optional<String> carries, List<Start> stays, Optional<Condition> joins, double power) implements Move {
        }
    }

    public record Start(String place, int blocks) {
    }

    /**
     * Something said in passing, once in the whole story: {@code {"when": {"type": "rpgmod:near", ...}, "after": 8,
     * "toward": {"place": "forest_hunting", "at": [12, 37]}, "says": ["say.rpgmod.x", {"text": "...", "answers": [...]}]}}.
     * What can be answered comes last: the player speaks to them for that when they like, or not at all.
     *
     * @param when   the first one of a scene for which it is so is said next
     * @param after  for how many seconds nothing has been said before
     * @param toward where they look and point meanwhile
     * @param leaves only for along: with that they go their own way until the next scene
     */
    public record Moment(Optional<Condition> when, int after, Optional<Toward> toward, List<Saying> says, boolean leaves) {
    }

    /**
     * A spot in the plan of a place, {@code {"place": "forest_hunting", "at": [12, 37]}}, or on a road,
     * {@code {"trail": "forest_road", "at": 640}}, or wherever something to be seen has found its ground,
     * {@code {"sight": "wood_cutting"}}.
     */
    public sealed interface Toward {
        record Place(String place, Line.Spot at) implements Toward {
        }

        record Road(String trail, int at) implements Toward {
        }

        record Seen(String sight) implements Toward {
        }

        private static Toward parse(Fields fields) {
            Toward toward = fields.has("sight") ? new Seen(fields.text("sight")) : fields.has("trail") ? new Road(fields.text("trail"), fields.whole("at", 0, 100000))
                    : new Place(fields.text("place"), Line.Spot.parse(fields.get("at"), fields.at("at")));
            fields.end();
            return toward;
        }
    }

    /** @param with the line of {@code there} they come with, if they wait for one */
    public record Brings(List<Identifier> mobs, Optional<Integer> with, int after) {
    }

    static Scene parse(JsonElement json) {
        Fields fields = Fields.of(json, "scene");
        Move move = move(Fields.of(fields.get("move"), fields.at("move")));
        boolean leads = move instanceof Move.Lead;
        if (!leads && (fields.has("waiting") || fields.has("danger"))) throw new IllegalArgumentException("only someone who leads has waiting and danger");
        if (move instanceof Move.Along && (fields.has("moving") || fields.has("brings"))) throw new IllegalArgumentException("someone who goes along has talks instead of moving, and brings nobody");
        Scene scene = new Scene(fields.text("person"), move,
                fields.has("brings") ? Optional.of(brings(Fields.of(fields.get("brings"), fields.at("brings")))) : Optional.empty(),
                texts(fields, "first"), texts(fields, "moving"), texts(fields, "waiting"), texts(fields, "danger"), texts(fields, "there"), moments(fields));
        fields.end();
        if (!(move instanceof Move.Along) && scene.talks().stream().anyMatch(Moment::leaves)) throw new IllegalArgumentException("only someone who goes along leaves");
        if (scene.brings().flatMap(Brings::with).filter(line -> line >= scene.there().size()).isPresent()) throw new IllegalArgumentException("they come with a line that nobody says");
        return scene;
    }

    private static Move move(Fields fields) {
        String type = fields.text("type");
        Move move = switch (type) {
            case "come" -> new Move.Come(fields.whole("far", 4, 64), fields.optionalText("trail"),
                    fields.has("start") ? Optional.of(start(Fields.of(fields.get("start"), fields.at("start")))) : Optional.empty());
            case "lead" -> new Move.Lead(fields.text("trail"), fields.whole("to", 1, 100000));
            case "go" -> new Move.Go(fields.text("place"), Line.Spot.parse(fields.get("at"), fields.at("at")), Json.integer(fields.get("yaw"), fields.at("yaw")), Floor.of(fields));
            case "along" -> {
                List<Start> stays = new ArrayList<>();
                if (fields.has("stays")) for (JsonElement one : fields.list("stays")) stays.add(start(Fields.of(one, fields.at("stays") + "[" + stays.size() + "]")));
                yield new Move.Along(fields.optionalText("hand").map(Identifier::parse), fields.has("shield") && fields.truth("shield"), fields.optionalText("carries"), List.copyOf(stays),
                        fields.has("joins") ? Optional.of(Rules.condition(fields.get("joins"), fields.at("joins"))) : Optional.empty(),
                        fields.has("power") ? fields.number("power", 0.1, 20) : 1);
            }
            default -> throw new IllegalArgumentException("unknown way to move " + type);
        };
        fields.end();
        return move;
    }

    private static List<Moment> moments(Fields fields) {
        List<Moment> moments = new ArrayList<>();
        if (fields.has("talks")) for (JsonElement one : fields.list("talks")) {
            Fields moment = Fields.of(one, "talks[" + moments.size() + "]");
            List<Saying> says = Saying.parse(moment.get("says"), moment.at("says"));
            boolean leaves = moment.has("leaves") && moment.truth("leaves");
            if (says.stream().limit(leaves ? says.size() : says.size() - 1).anyMatch(saying -> !saying.answers().isEmpty())) throw new IllegalArgumentException(moment.at("says") + " goes on after a question");
            moments.add(new Moment(moment.has("when") ? Optional.of(Rules.condition(moment.get("when"), moment.at("when"))) : Optional.empty(),
                    moment.has("after") ? moment.whole("after", 0, 3600) : 8, moment.has("toward") ? Optional.of(Toward.parse(Fields.of(moment.get("toward"), moment.at("toward")))) : Optional.empty(), says, leaves));
            moment.end();
        }
        return List.copyOf(moments);
    }

    private static Start start(Fields fields) {
        Start start = new Start(fields.text("place"), fields.whole("blocks", 1, 10000));
        fields.end();
        return start;
    }

    private static Brings brings(Fields fields) {
        Brings brings = new Brings(fields.list("mobs").stream().map(mob -> Identifier.parse(mob.getAsString())).toList(),
                fields.has("with") ? Optional.of(fields.whole("with", 0, 20)) : Optional.empty(), fields.whole("after", 0, 1200));
        fields.end();
        return brings;
    }

    private static List<String> texts(Fields fields, String field) {
        if (!fields.has(field)) return List.of();
        List<String> texts = new ArrayList<>();
        fields.list(field).forEach(text -> texts.add(text.getAsString()));
        return List.copyOf(texts);
    }

    void check(Consumer<String> problem) {
        brings.ifPresent(all -> all.mobs().stream().filter(mob -> !BuiltInRegistries.ENTITY_TYPE.containsKey(mob)).distinct()
                .forEach(mob -> problem.accept("brings unknown mob " + mob)));
        if (move instanceof Move.Along along) {
            along.hand().filter(item -> !BuiltInRegistries.ITEM.containsKey(item)).ifPresent(item -> problem.accept("holds unknown item " + item));
            along.carries().filter(id -> !Keepsakes.exists(id)).ifPresent(id -> problem.accept("carries unknown keepsake " + id));
            along.joins().ifPresent(when -> when.check(problem));
        }
        for (Moment moment : talks) {
            moment.when().ifPresent(when -> when.check(problem));
            if (moment.toward().orElse(null) instanceof Toward.Seen seen && !DataFolders.has("sights", RpgIds.id(seen.sight()))) problem.accept("points at unknown sight " + seen.sight());
            moment.says().forEach(saying -> saying.check(problem));
        }
    }
}
