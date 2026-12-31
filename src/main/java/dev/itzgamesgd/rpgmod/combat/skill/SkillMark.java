package dev.itzgamesgd.rpgmod.combat.skill;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import java.util.ArrayList;
import java.util.List;

/** What a strike leaves on whoever it hits, besides its damage. Runes are made of these (decision 0050). */
sealed interface SkillMark {
    /** @param damage each second, times the player's attack */
    record Burn(double damage, int seconds) implements SkillMark {
    }

    /**
     * From the one who was hit to the nearest enemy who was not, and on from there.
     *
     * @param damage times the player's attack, for each it reaches
     * @param reach  blocks from one to the next
     * @param every  ticks from one to the next, or 0 if it reaches all of them at once (decision 0102)
     */
    record Chain(double damage, int jumps, double reach, int every) implements SkillMark {
    }

    /**
     * It twitches for these ticks and drops whatever it was about to do (decision 0102).
     *
     * @param groggy what it adds to the gauge of a boss, which goes on instead
     */
    record Shock(int ticks, int groggy) implements SkillMark {
    }

    static SkillMark parse(Fields fields) {
        String type = fields.text("type");
        SkillMark mark = switch (type) {
            case "burn" -> new Burn(fields.number("damage", 0, 100), fields.whole("seconds", 1, 60));
            case "chain" -> new Chain(fields.number("damage", 0, 100), fields.whole("jumps", 1, 20), fields.number("reach", 0.5, 16), fields.has("every") ? fields.whole("every", 0, 20) : 0);
            case "shock" -> new Shock(fields.whole("ticks", 1, 100), fields.whole("groggy", 0, 1000));
            default -> throw new IllegalArgumentException(fields.at("type") + " must be burn, chain or shock, not " + type);
        };
        fields.end();
        return mark;
    }

    /** All of them of something that may have some. */
    static List<SkillMark> all(Fields fields) {
        List<SkillMark> marks = new ArrayList<>();
        if (fields.has("marks")) {
            for (JsonElement mark : fields.list("marks")) marks.add(parse(Fields.of(mark, fields.at("marks") + "[" + marks.size() + "]")));
        }
        return List.copyOf(marks);
    }

    /** What they do to the one who was hit, times the player's attack. */
    static double damage(List<SkillMark> marks) {
        return marks.stream().mapToDouble(mark -> mark instanceof Burn burn ? burn.damage() * burn.seconds() : 0).sum();
    }
}
