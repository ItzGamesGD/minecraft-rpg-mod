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

    /**
     * Frost settles on it: every heap makes it slower, and enough of them freeze it ({@link Colds}, decision 0103).
     *
     * @param freezes whether it freezes at once if there is some on it already
     */
    record Frost(int heaps, boolean freezes) implements SkillMark {
    }

    /** It freezes for these ticks. @param groggy what it adds to the gauge of a boss, which is only slowed */
    record Freeze(int ticks, int groggy) implements SkillMark {
    }

    /** @param by how much slower it is, from 0 to 1 */
    record Slow(double by, int ticks) implements SkillMark {
    }

    /** It is thrown up into the air. @param groggy what it adds to the gauge of a boss, which stays on the ground */
    record Lift(double height, int groggy) implements SkillMark {
    }

    /** So many spikes of ice shoot up under it. They are only seen. */
    record Spikes(int count) implements SkillMark {
    }

    static SkillMark parse(Fields fields) {
        String type = fields.text("type");
        SkillMark mark = switch (type) {
            case "burn" -> new Burn(fields.number("damage", 0, 100), fields.whole("seconds", 1, 60));
            case "chain" -> new Chain(fields.number("damage", 0, 100), fields.whole("jumps", 1, 20), fields.number("reach", 0.5, 16), fields.has("every") ? fields.whole("every", 0, 20) : 0);
            case "shock" -> new Shock(fields.whole("ticks", 1, 100), fields.whole("groggy", 0, 1000));
            case "frost" -> new Frost(fields.whole("heaps", 1, Colds.FULL), fields.has("freezes") && fields.truth("freezes"));
            case "freeze" -> new Freeze(fields.whole("ticks", 1, 100), fields.whole("groggy", 0, 1000));
            case "slow" -> new Slow(fields.number("by", 0.05, 0.95), fields.whole("ticks", 1, 200));
            case "lift" -> new Lift(fields.number("height", 0.2, 6), fields.whole("groggy", 0, 1000));
            case "spikes" -> new Spikes(fields.whole("count", 1, 20));
            default -> throw new IllegalArgumentException(fields.at("type") + " must be burn, chain, shock, frost, freeze, slow, lift or spikes, not " + type);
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
