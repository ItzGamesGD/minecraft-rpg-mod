package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.data.Json;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Counting;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Something said in passing, shown over the head of whoever says it (decision 0061). Either only its translation key or
 *
 * <pre>{@code
 * {"text": "say.rpgmod.x", "when": {"type": "rpgmod:unlocked", ...},   // only then, and then before anything else
 *  "toward": "royal_smith"}                                            // points there: an npc, or [x, z] in the plan
 * }</pre>
 *
 * With a condition that counts something, the text may contain that number as {@code %s}.
 */
public record Line(String text, Optional<Condition> when, Optional<Toward> toward) {
    /** Where someone points: one of the two. */
    public record Toward(Optional<String> npc, Optional<Spot> spot) {
    }

    /** A column in the structure's own plan: north up, front south. */
    public record Spot(int x, int z) {
        static Spot parse(JsonElement element, String where) {
            if (!element.isJsonArray() || element.getAsJsonArray().size() != 2) throw new IllegalArgumentException(where + " must be [x, z]");
            return new Spot(Json.integer(element.getAsJsonArray().get(0), where + " x"), Json.integer(element.getAsJsonArray().get(1), where + " z"));
        }
    }

    static List<Line> parse(List<JsonElement> elements, String where) {
        List<Line> lines = new ArrayList<>();
        for (JsonElement element : elements) {
            String at = where + "[" + lines.size() + "]";
            if (element.isJsonPrimitive()) {
                lines.add(new Line(element.getAsString(), Optional.empty(), Optional.empty()));
                continue;
            }
            Fields fields = Fields.of(element, at);
            String text = fields.text("text");
            Optional<Condition> when = fields.has("when") ? Optional.of(Rules.condition(fields.get("when"), fields.at("when"))) : Optional.empty();
            Optional<Toward> toward = Optional.empty();
            if (fields.has("toward")) {
                toward = Optional.of(fields.get("toward").isJsonArray()
                        ? new Toward(Optional.empty(), Optional.of(Spot.parse(fields.get("toward"), fields.at("toward"))))
                        : new Toward(Optional.of(fields.text("toward")), Optional.empty()));
            }
            fields.end();
            lines.add(new Line(text, when, toward));
        }
        return List.copyOf(lines);
    }

    void check(Consumer<String> problem) {
        when.ifPresent(condition -> condition.check(problem));
        toward.flatMap(Toward::npc).filter(npc -> !DataFolders.has("npcs", RpgIds.id(npc)))
                .ifPresent(npc -> problem.accept("points to unknown npc " + npc));
    }

    boolean fits(ServerPlayer player) {
        return when.isEmpty() || when.get().test(player);
    }

    Component to(ServerPlayer player) {
        return when.isPresent() && when.get() instanceof Counting counting ? Component.translatable(text, counting.count(player)) : Component.translatable(text);
    }
}
