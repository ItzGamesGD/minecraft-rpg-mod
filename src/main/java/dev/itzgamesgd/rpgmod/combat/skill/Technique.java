package dev.itzgamesgd.rpgmod.combat.skill;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import java.util.ArrayList;
import java.util.List;

/**
 * Something the sword itself can do once an upgrade has opened it (decision 0073), read from
 * {@code data/rpgmod/techniques/<id>.json}. It needs no key and no mana. Its name is under
 * {@code technique.rpgmod.<id>}, and what it does under {@code .about} of that.
 *
 * <pre>{@code
 * { "on": "third_strike", "parts": [ ... ] }              // the parts of a skill, with every third strike
 * { "on": "nearly_dead", "below": 0.1, "damage": 3 }      // a blow at an enemy with so little health left
 * }</pre>
 */
sealed interface Technique {
    record ThirdStrike(List<SkillPart> parts) implements Technique {
        public ThirdStrike {
            parts = List.copyOf(parts);
        }
    }

    /**
     * @param below  the share of its health
     * @param damage times the blow
     */
    record NearlyDead(double below, double damage) implements Technique {
    }

    static Technique parse(JsonElement json) {
        Fields fields = Fields.of(json, "technique");
        String on = fields.text("on");
        Technique technique = switch (on) {
            case "third_strike" -> {
                List<SkillPart> parts = new ArrayList<>();
                for (JsonElement part : fields.list("parts")) parts.add(SkillPart.parse(Fields.of(part, fields.at("parts") + "[" + parts.size() + "]")));
                if (parts.stream().anyMatch(SkillPart.Dash.class::isInstance)) throw new IllegalArgumentException(fields.at("parts") + " must not move the player");
                yield new ThirdStrike(parts);
            }
            case "nearly_dead" -> new NearlyDead(fields.number("below", 0.01, 1), fields.number("damage", 1, 100));
            default -> throw new IllegalArgumentException(fields.at("on") + " must be third_strike or nearly_dead, not " + on);
        };
        fields.end();
        return technique;
    }
}
