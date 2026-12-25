package dev.itzgamesgd.rpgmod.gear.smithing;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.data.Json;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/**
 * How one class's weapon grows, read from {@code data/rpgmod/smithing/<class>.json}: tier by tier, each with its steps.
 * The highest level of a tier is the number of its steps, so both are changed in the file.
 *
 * <pre>{@code
 * {
 *   "model": "rpgmod:swordsman_sword", // the item model of the weapon while no rune changes it
 *   "cracked_model": "rpgmod:swordsman_sword_cracked",
 *   "tiers": [
 *     {
 *       "name": "weapon.rpgmod.crude", // translation key with a place for the weapon's name
 *       "rune_grade": 1,               // the highest rune it can carry
 *       "attack": 0,                   // at +0; not below the last step of the tier before
 *       "steps": [                     // the first step leads to +1
 *         { "attack": 1.0,             // attack added at this level in total, not on top of the level before
 *           "opens": "wide_slash",     // the technique it opens for good, a file of techniques (decision 0073); may be left out
 *           "money": { "gold": 50 }, "materials": { "iron_scrap": 5 } }
 *       ],
 *       "breakthrough": {              // to the next tier; none for the last
 *         "when": { "type": "rpgmod:quest_finished", "quest": "stone_buyer" }, // may be left out
 *         "message": "message.rpgmod.smith.crystal_first",                     // told while it is not so
 *         "money": { "gold": 2000 }, "materials": { "steel": 20 } }
 *     }
 *   ]
 * }
 * }</pre>
 */
public record SmithingTrack(Identifier model, Identifier cracked, List<Tier> tiers) {
    /** By currency and by material, in the order of the file. */
    public record Cost(Map<String, Integer> money, Map<String, Integer> materials) {
        public Cost {
            money = Collections.unmodifiableMap(new LinkedHashMap<>(money));
            materials = Collections.unmodifiableMap(new LinkedHashMap<>(materials));
        }

        private static Cost parse(Fields fields) {
            return new Cost(amounts(fields, "money"), amounts(fields, "materials"));
        }

        private static Map<String, Integer> amounts(Fields fields, String field) {
            JsonElement given = fields.get(field);
            if (!given.isJsonObject()) throw new IllegalArgumentException(fields.at(field) + " must be an object of id and count");
            Map<String, Integer> amounts = new LinkedHashMap<>();
            given.getAsJsonObject().entrySet().forEach(entry -> {
                String where = fields.at(field) + "." + entry.getKey();
                int count = Json.integer(entry.getValue(), where);
                if (count < 1) throw new IllegalArgumentException(where + " must be at least 1");
                amounts.put(entry.getKey(), count);
            });
            return amounts;
        }
    }

    public record Step(double attack, Cost cost, Optional<String> opens) {
    }

    /**
     * @param when    what has to be so first
     * @param message translation key of what the player is told until then
     */
    public record Breakthrough(Optional<Condition> when, Optional<String> message, Cost cost) {
    }

    /** @param name translation key with a place for the weapon's name */
    public record Tier(String name, int runeGrade, double attack, List<Step> steps, Optional<Breakthrough> breakthrough) {
        public Tier {
            steps = List.copyOf(steps);
        }

        public int maxLevel() {
            return steps.size();
        }

        /** The step that leads from this level to the next. Only below {@link #maxLevel()}. */
        public Step next(int level) {
            return steps.get(level);
        }

        /** Attack at this level. One above the last, left over from a longer tier, counts as the last. */
        double attack(int level) {
            return level == 0 ? attack : steps.get(Math.min(level, maxLevel()) - 1).attack();
        }
    }

    public SmithingTrack {
        tiers = List.copyOf(tiers);
    }

    /** The tier the weapon is of. One above the last, left over from a longer track, counts as the last. */
    public Tier tier(WeaponState weapon) {
        return tiers.get(Math.min(weapon.tier(), tiers.size() - 1));
    }

    /** Attack the weapon adds. A crack takes nothing from it (decision 0058). */
    public double attack(WeaponState weapon) {
        return tier(weapon).attack(weapon.level());
    }

    /** The techniques that are open to it, in the order they were opened. A breakthrough takes none away. */
    public List<String> opened(WeaponState weapon) {
        List<String> opened = new ArrayList<>();
        for (int i = 0; i <= Math.min(weapon.tier(), tiers.size() - 1); i++) {
            List<Step> steps = tiers.get(i).steps();
            steps.subList(0, i < weapon.tier() ? steps.size() : Math.min(weapon.level(), steps.size())).forEach(step -> step.opens().ifPresent(opened::add));
        }
        return opened;
    }

    /** Reads a track. Throws {@link IllegalArgumentException} with a readable reason. */
    public static SmithingTrack parse(JsonElement element) {
        Fields fields = Fields.of(element, "track");
        Identifier model = Identifier.parse(fields.text("model"));
        Identifier cracked = Identifier.parse(fields.text("cracked_model"));
        List<Tier> tiers = new ArrayList<>();
        double before = 0;
        List<JsonElement> given = fields.list("tiers");
        if (given.isEmpty()) throw new IllegalArgumentException("tiers must not be empty");
        for (JsonElement each : given) {
            Tier tier = tier(Fields.of(each, fields.at("tiers") + "[" + tiers.size() + "]"), before);
            if (tier.breakthrough().isPresent() != tiers.size() < given.size() - 1) {
                throw new IllegalArgumentException(fields.at("tiers") + "[" + tiers.size() + "]: every tier but the last needs a breakthrough");
            }
            before = tier.attack(tier.maxLevel());
            tiers.add(tier);
        }
        fields.end();
        return new SmithingTrack(model, cracked, tiers);
    }

    /** @param least the attack of the tier before, below which a breakthrough must not lead */
    private static Tier tier(Fields fields, double least) {
        double attack = fields.number("attack", 0, 100_000);
        if (attack < least) throw new IllegalArgumentException(fields.at("attack") + " must not be below " + least + ", the last of the tier before");
        List<Step> steps = new ArrayList<>();
        double before = attack;
        for (JsonElement each : fields.list("steps")) {
            Fields step = Fields.of(each, fields.at("steps") + "[" + steps.size() + "]");
            double next = step.number("attack", 0, 100_000);
            if (next <= before) throw new IllegalArgumentException(step.at("attack") + " must be higher than the step before");
            before = next;
            steps.add(new Step(next, Cost.parse(step), step.optionalText("opens")));
            step.end();
        }
        if (steps.isEmpty()) throw new IllegalArgumentException(fields.at("steps") + " must not be empty");
        Optional<Breakthrough> breakthrough = Optional.empty();
        if (fields.has("breakthrough")) {
            Fields way = Fields.of(fields.get("breakthrough"), fields.at("breakthrough"));
            Optional<Condition> when = way.has("when") ? Optional.of(Rules.condition(way.get("when"), way.at("when"))) : Optional.empty();
            Optional<String> message = way.optionalText("message");
            if (when.isPresent() != message.isPresent()) throw new IllegalArgumentException(way.at("message") + " goes together with when");
            breakthrough = Optional.of(new Breakthrough(when, message, Cost.parse(way)));
            way.end();
        }
        Tier tier = new Tier(fields.text("name"), fields.whole("rune_grade", 1, 100), attack, steps, breakthrough);
        fields.end();
        return tier;
    }
}
