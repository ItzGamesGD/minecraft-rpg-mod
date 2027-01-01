package dev.itzgamesgd.rpgmod.combat.mob;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.combat.fight.Attack;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/**
 * How a mob strikes, read from {@code data/rpgmod/mobs/<mob>.json} (decision 0034):
 * {@code {"strike_ticks": 9, "swing_ticks": 22, "reach": 1.7}}. One in armor that not every weapon gets through
 * (decision 0070) also has {@code "armor": {"opens_to": <condition>, "heavy_after": 30, "breaks_at": 0.5}}. What else it
 * can do is in {@code "habits"}, see {@link Habit}; one that is not over once it is dead has
 * {@code "bursts": {"after": 14, "reach": 2.4, "damage": 0.8}} (decision 0082). One with a shield has
 * {@code "shield": {"degrees": 150, "lets": 0.15}}, and one that would rather throw than come near
 * {@code "keeps_off": 9} (decision 0091). One of stone (decision 0094) holds its guard at all times, {@code "always": true} in
 * its shield, and turns no faster than {@code "turns": 4} degrees a tick, so that one can get behind it.
 * One that fights more simply against whoever is new to fighting (decision 0110) has
 * {@code "blunt": {"until": <condition>, "strike_ticks": 12, "swing_ticks": 30}}: until its target meets the condition it
 * winds up and stays open longer, no longer turns once it has raised its weapon and does none of its habits.
 *
 * @param strike ticks from the warning until the blow
 * @param swing  ticks until the swing is over; what is left after the blow is the opening to hit back
 * @param reach  how far from its middle the blow lands, in blocks
 * @param keepsOff nearer than this, in blocks, it stays where it is and throws; 0 for whoever comes close
 * @param turns  how many degrees it turns in a tick at most; 0 for as many as it likes
 * @param blunt  how it fights whoever is new to fighting, if it does so differently
 */
public record AttackPattern(int strike, int swing, double reach, Optional<Armor> armor, List<Habit> habits, Optional<Burst> bursts, Optional<Shield> shield, double keepsOff,
                            double turns, Optional<Blunt> blunt) {
    /**
     * How it fights whoever does not meet {@code until} yet (decision 0110).
     *
     * @param strike ticks from the warning until the blow, at least as many as its usual
     * @param swing  ticks until the swing is over
     */
    public record Blunt(Condition until, int strike, int swing) {
        private static Blunt parse(Fields fields, int usual) {
            Condition until = Rules.condition(fields.get("until"), fields.at("until"));
            int strike = fields.whole("strike_ticks", usual, 200);
            Blunt blunt = new Blunt(until, strike, fields.whole("swing_ticks", strike + 1, 200));
            fields.end();
            return blunt;
        }
    }

    /**
     * @param degrees how wide in front of it the shield covers
     * @param lets    the share of a blow that gets through
     * @param always  whether its own blows do not open it, and only staggering does
     */
    public record Shield(double degrees, double lets, boolean always) {
        private static Shield parse(Fields fields) {
            Shield shield = new Shield(fields.number("degrees", 10, 360), fields.number("lets", 0, 1), fields.has("always") && fields.truth("always"));
            fields.end();
            return shield;
        }
    }

    /**
     * @param opensTo    whose blows get through. Everyone else's do nothing and throw them back
     * @param heavyAfter seconds into a fight after which its own can no longer be parried and hurt more and more, so that
     *                   nobody holds out against it forever
     * @param breaksAt   the share of its health at which those blows have broken it. From then on it is a mob like others (decision 0072)
     */
    public record Armor(Condition opensTo, int heavyAfter, double breaksAt) {
        private static Armor parse(Fields fields) {
            Armor armor = new Armor(Rules.condition(fields.get("opens_to"), fields.at("opens_to")), fields.whole("heavy_after", 5, 600),
                    fields.number("breaks_at", 0, 1));
            fields.end();
            return armor;
        }
    }

    /**
     * What only this kind does (decision 0082), now and then and only to those who have learned to dodge and parry:
     *
     * <pre>{@code
     * {
     *   "from": 2.5, "range": 5.5,           // begins when someone is this far away
     *   "again": 100,                        // ticks before it does so again
     *   "every": 3,                          // optional: instead of that, every third time it strikes
     *   "broken": true,                      // optional: only once its armor lies in pieces
     *   "throws": "minecraft:iron_sword",    // optional: what flies, if it does not hold it anyway
     *   "rallies": 10,                       // optional: at its first blow it cheers on those of its kind this far around, unless it is hit before
     *   "plants": 10,                        // optional: at its first blow it sets up a banner under which those of its kind this far around fight better
     *   "crashes": 50,                       // optional: for how many ticks it stands open once it has run into something hard
     *   "when": <condition>,                 // optional: only against whoever meets it, so that its habits come one after another (decision 0110)
     *   "animation": "leap", "strikes": ...  // see combat.fight.Attack; damage is times its own
     * }
     * }</pre>
     */
    public record Habit(Attack attack, double from, double range, int again, int every, boolean broken, Optional<Identifier> thrown, double rallies, double plants, int crashes,
                        Optional<Condition> when) {
        private static Habit parse(JsonElement element, String where) {
            Fields fields = Fields.of(element, where);
            double range = fields.number("range", 0.5, 20);
            Habit habit = new Habit(Attack.parse(fields), fields.has("from") ? fields.number("from", 0, range) : 0, range, fields.has("again") ? fields.whole("again", 1, 2400) : 0,
                    fields.has("every") ? fields.whole("every", 2, 20) : 0, fields.has("broken") && fields.truth("broken"), fields.optionalText("throws").map(Identifier::parse),
                    fields.has("rallies") ? fields.number("rallies", 1, 32) : 0, fields.has("plants") ? fields.number("plants", 1, 32) : 0,
                    fields.has("crashes") ? fields.whole("crashes", 1, 200) : 0,
                    fields.has("when") ? Optional.of(Rules.condition(fields.get("when"), fields.at("when"))) : Optional.empty());
            if (habit.again == 0 == (habit.every == 0)) throw new IllegalArgumentException(where + " needs either again or every");
            fields.end();
            return habit;
        }
    }

    /**
     * What it leaves behind breaks out of the ground around it.
     *
     * @param after  ticks after its death
     * @param reach  how far around it
     * @param damage times its own
     */
    public record Burst(int after, double reach, double damage) {
        private static Burst parse(Fields fields) {
            // Its body is gone after twenty.
            Burst burst = new Burst(fields.whole("after", 8, 19), fields.number("reach", 0.5, 8), fields.number("damage", 0, 10));
            fields.end();
            return burst;
        }
    }

    static final AttackPattern FALLBACK = new AttackPattern(9, 22, 1.7, Optional.empty(), List.of(), Optional.empty(), Optional.empty(), 0, 0, Optional.empty());

    static AttackPattern parse(JsonElement element) {
        Fields fields = Fields.of(element, "mob");
        // A strike shorter than this nobody can read.
        int strike = fields.whole("strike_ticks", 6, 200);
        List<Habit> habits = new ArrayList<>();
        if (fields.has("habits")) for (JsonElement habit : fields.list("habits")) habits.add(Habit.parse(habit, fields.at("habits") + "[" + habits.size() + "]"));
        AttackPattern pattern = new AttackPattern(strike, fields.whole("swing_ticks", strike + 1, 200), fields.number("reach", 0.6, 8),
                fields.has("armor") ? Optional.of(Armor.parse(Fields.of(fields.get("armor"), fields.at("armor")))) : Optional.empty(), List.copyOf(habits),
                fields.has("bursts") ? Optional.of(Burst.parse(Fields.of(fields.get("bursts"), fields.at("bursts")))) : Optional.empty(),
                fields.has("shield") ? Optional.of(Shield.parse(Fields.of(fields.get("shield"), fields.at("shield")))) : Optional.empty(),
                fields.has("keeps_off") ? fields.number("keeps_off", 1, 20) : 0, fields.has("turns") ? fields.number("turns", 0.5, 90) : 0,
                fields.has("blunt") ? Optional.of(Blunt.parse(Fields.of(fields.get("blunt"), fields.at("blunt")), strike)) : Optional.empty());
        fields.end();
        return pattern;
    }
}
