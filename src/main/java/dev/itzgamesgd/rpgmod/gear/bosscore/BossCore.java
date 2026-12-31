package dev.itzgamesgd.rpgmod.gear.bosscore;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingTrack;
import java.util.Optional;

/**
 * One core, read from {@code data/rpgmod/cores/<id>.json}. Its name is {@code core.rpgmod.<id>}, what it does
 * {@code core.rpgmod.<id>.about}:
 *
 * <pre>{@code
 * {
 *   "grade": 1,                                     // every piece of the armor must have come this far, 1 for E
 *   "forging": { "money": { "gold": 500 }, "materials": { "steel": 10 } },  // optional: what the smith takes to work it into an ornament
 *   "power": { "type": "counter", "more": 0.25 },   // see CorePower
 *   "earned_when": { "type": "rpgmod:unlocked", "unlock": "bandit_chief_down" } // optional: whoever is this far has beaten its boss
 * }
 * }</pre>
 */
record BossCore(int grade, SmithingTrack.Cost forging, CorePower power, Optional<Condition> earned) {
    private static Fields forging(Fields fields) {
        return Fields.of(fields.get("forging"), fields.at("forging"));
    }

    static BossCore parse(JsonElement json) {
        Fields fields = Fields.of(json, "core");
        BossCore core = new BossCore(fields.whole("grade", 1, 100), fields.has("forging") ? SmithingTrack.Cost.parse(forging(fields)) : SmithingTrack.Cost.NONE,
                CorePower.parse(Fields.of(fields.get("power"), fields.at("power"))),
                fields.has("earned_when") ? Optional.of(Rules.condition(fields.get("earned_when"), fields.at("earned_when"))) : Optional.empty());
        fields.end();
        return core;
    }
}
