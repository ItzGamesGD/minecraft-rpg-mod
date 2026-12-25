package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.data.Json;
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
 *   "brings": {"mobs": ["rpgmod:mossear_goblin"], "after": 30},   // optional: come after the player, so many ticks later
 *                                                  // or with "storm": {"place": "forest_village", "from": [50, 26], "to": [37, 25]} go there, even if goblins stay out of it otherwise
 *   "moving": ["say.rpgmod.young_man.help"],       // translation keys, said one after the other on the way
 *   "waiting": [], "danger": [],                   // only for lead: while the player is behind, and with enemies ahead
 *   "there": []                                    // once the person has arrived
 * }
 * }</pre>
 */
public record Scene(String person, Move move, Optional<Brings> brings, List<String> moving, List<String> waiting, List<String> danger, List<String> there) {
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

        /** Runs to a spot in a place and stays there: {@code {"type": "go", "place": "forest_village", "at": [-4, -10], "yaw": 0}}. */
        record Go(String place, Line.Spot at, float yaw) implements Move {
        }
    }

    public record Start(String place, int blocks) {
    }

    public record Brings(List<Identifier> mobs, int after, Optional<Storm> storm) {
    }

    /** Two spots of a place: they come from the one and make trouble around the other. */
    public record Storm(String place, Line.Spot from, Line.Spot to) {
    }

    static Scene parse(JsonElement json) {
        Fields fields = Fields.of(json, "scene");
        Move move = move(Fields.of(fields.get("move"), fields.at("move")));
        boolean leads = move instanceof Move.Lead;
        if (!leads && (fields.has("waiting") || fields.has("danger"))) throw new IllegalArgumentException("only someone who leads has waiting and danger");
        Scene scene = new Scene(fields.text("person"), move,
                fields.has("brings") ? Optional.of(brings(Fields.of(fields.get("brings"), fields.at("brings")))) : Optional.empty(),
                texts(fields, "moving"), texts(fields, "waiting"), texts(fields, "danger"), texts(fields, "there"));
        fields.end();
        return scene;
    }

    private static Move move(Fields fields) {
        String type = fields.text("type");
        Move move = switch (type) {
            case "come" -> new Move.Come(fields.whole("far", 4, 64), fields.optionalText("trail"),
                    fields.has("start") ? Optional.of(start(Fields.of(fields.get("start"), fields.at("start")))) : Optional.empty());
            case "lead" -> new Move.Lead(fields.text("trail"), fields.whole("to", 1, 100000));
            case "go" -> new Move.Go(fields.text("place"), Line.Spot.parse(fields.get("at"), fields.at("at")), Json.integer(fields.get("yaw"), fields.at("yaw")));
            default -> throw new IllegalArgumentException("unknown way to move " + type);
        };
        fields.end();
        return move;
    }

    private static Start start(Fields fields) {
        Start start = new Start(fields.text("place"), fields.whole("blocks", 1, 10000));
        fields.end();
        return start;
    }

    private static Brings brings(Fields fields) {
        Brings brings = new Brings(fields.list("mobs").stream().map(mob -> Identifier.parse(mob.getAsString())).toList(), fields.whole("after", 0, 1200),
                fields.has("storm") ? Optional.of(storm(Fields.of(fields.get("storm"), fields.at("storm")))) : Optional.empty());
        fields.end();
        return brings;
    }

    private static Storm storm(Fields fields) {
        Storm storm = new Storm(fields.text("place"), Line.Spot.parse(fields.get("from"), fields.at("from")), Line.Spot.parse(fields.get("to"), fields.at("to")));
        fields.end();
        return storm;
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
    }
}
