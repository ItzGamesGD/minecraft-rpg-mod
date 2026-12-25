package dev.itzgamesgd.rpgmod.zone.barrier;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.List;

/**
 * One barrier, read from {@code data/rpgmod/barriers/<id>.json} (decision 0039):
 *
 * <pre>{@code
 * {
 *   "regions": ["desert", "winter"],      // what it keeps a player out of
 *   "open_when": {"type": "rpgmod:unlocked", "unlock": "bandit_chief_down"}, // see Rules
 *   "message": "message.rpgmod.barrier.bandit_chief" // what a player at the barrier is told
 * }
 * }</pre>
 */
public record Barrier(List<String> regions, Condition openWhen, String message) {
    static Barrier parse(JsonElement element) {
        Fields fields = Fields.of(element, "the file");
        Barrier barrier = new Barrier(fields.list("regions").stream().map(JsonElement::getAsString).toList(),
                Rules.condition(fields.get("open_when"), "open_when"), fields.text("message"));
        fields.end();
        return barrier;
    }
}
