package dev.itzgamesgd.rpgmod.combat.mob;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.Optional;

/**
 * How a mob strikes, read from {@code data/rpgmod/mobs/<mob>.json} (decision 0034):
 * {@code {"strike_ticks": 9, "swing_ticks": 22, "reach": 1.7}}. One in armor that not every weapon gets through
 * (decision 0070) also has {@code "armor": {"opens_to": <condition>, "heavy_after": 30, "breaks_at": 0.5}}.
 *
 * @param strike ticks from the warning until the blow
 * @param swing  ticks until the swing is over; what is left after the blow is the opening to hit back
 * @param reach  how far from its middle the blow lands, in blocks
 */
public record AttackPattern(int strike, int swing, double reach, Optional<Armor> armor) {
    /**
     * @param opensTo    whose blows get through. Everyone else's do nothing and throw them back
     * @param heavyAfter seconds into a fight after which its own can no longer be parried and hurt more and more, so that
     *                   nobody holds out against it forever
     * @param breaksAt   the share of its health at which those blows have broken it. From then on it is a mob like others (decision 0072)
     */
    public record Armor(Condition opensTo, int heavyAfter, double breaksAt) {
    }

    static final AttackPattern FALLBACK = new AttackPattern(9, 22, 1.7, Optional.empty());

    static AttackPattern parse(JsonElement element) {
        Fields fields = Fields.of(element, "mob");
        // A strike shorter than this nobody can read.
        int strike = fields.whole("strike_ticks", 6, 200);
        AttackPattern pattern = new AttackPattern(strike, fields.whole("swing_ticks", strike + 1, 200), fields.number("reach", 0.6, 8),
                fields.has("armor") ? Optional.of(armor(Fields.of(fields.get("armor"), fields.at("armor")))) : Optional.empty());
        fields.end();
        return pattern;
    }

    private static Armor armor(Fields fields) {
        Armor armor = new Armor(Rules.condition(fields.get("opens_to"), fields.at("opens_to")), fields.whole("heavy_after", 5, 600),
                fields.number("breaks_at", 0, 1));
        fields.end();
        return armor;
    }
}
