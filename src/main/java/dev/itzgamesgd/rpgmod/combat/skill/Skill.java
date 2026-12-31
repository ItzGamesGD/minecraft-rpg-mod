package dev.itzgamesgd.rpgmod.combat.skill;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.Identifier;

/**
 * One skill, read from {@code data/<namespace>/skills/<id>.json}:
 *
 * <pre>{@code
 * {
 *   "name": "skill.rpgmod.leap_smash",      // translation key; its description is under <name>.about
 *   "icon": "rpgmod:icon/leap_smash",      // a sprite of 16 x 16
 *   "mana": 20,
 *   "cooldown": 4,                          // seconds, from the press
 *   "damage_per_point": 0.1,                // each skill point in its slot makes it this much stronger
 *   "parts": [
 *     { "type": "motion", "name": "smash", "ticks": 16, "strike": 8 },     // how the body goes through it ({@link SkillMotion}); without one the arm just swings
 *     { "type": "dash", "ticks": 6, "distance": 6 },
 *     { "type": "leap", "ticks": 8, "distance": 3.5, "height": 1.3 },      // at whom the player looks at
 *     { "type": "strike", "at": 1, "ticks": 6, "reach": 2, "angle": 200, "damage": 1.5, "knockback": 0.3, "most": 1,
 *       "marks": [ { "type": "burn", "damage": 0.2, "seconds": 3 } ] },   // {@link SkillMark}; both may be left out
 *     { "type": "cut", "at": 6, "reach": 2.5, "angle": 200, "tilt": 20, "color": "#FFDC82" },     // a crescent of light
 *     { "type": "drop", "at": 6, "ticks": 8, "ahead": 2, "reach": 5, "damage": 2, "item": "rpgmod:sky_sword", "size": 2.6, "color": "#E6F0FF" },
 *     { "type": "slam", "at": 8, "ahead": 1.4, "reach": 1.6, "color": "#E6F0FF" },
 *     { "type": "look", "at": 6, "particle": "minecraft:crit", "reach": 1.5, "angle": 90, "count": 3 },
 *     { "type": "sound", "sound": "minecraft:entity.player.attack.sweep", "volume": 1, "pitch": 0.9 }
 *   ]
 * }
 * }</pre>
 */
record Skill(String name, Identifier icon, int mana, int cooldownTicks, double damagePerPoint, List<SkillPart> parts) {
    Skill {
        parts = List.copyOf(parts);
    }

    static Skill parse(JsonElement json) {
        Fields fields = Fields.of(json, "skill");
        List<SkillPart> parts = new ArrayList<>();
        for (JsonElement part : fields.list("parts")) parts.add(SkillPart.parse(Fields.of(part, fields.at("parts") + "[" + parts.size() + "]")));
        Skill skill = new Skill(fields.text("name"), Identifier.parse(fields.text("icon")), fields.whole("mana", 0, 10000),
                (int) Math.round(fields.number("cooldown", 0, 3600) * 20), fields.number("damage_per_point", 0, 10), parts);
        fields.end();
        return skill;
    }

    String about() {
        return name + ".about";
    }

    /** From the press to the end of the last part. The arm may still be on its way back then; another skill can begin. */
    int ticks() {
        return ticks(parts);
    }

    static int ticks(List<SkillPart> parts) {
        return parts.stream().filter(p -> !(p instanceof SkillPart.Motion)).mapToInt(p -> p.at() + p.ticks()).max().orElse(0);
    }

    /** Whether it has a motion of its own, so that the game's swing would only be in its way. */
    boolean moves() {
        return parts.stream().anyMatch(SkillPart.Motion.class::isInstance);
    }

    /** What the points in its slot multiply its damage by. */
    double power(int points) {
        return 1 + points * damagePerPoint;
    }

    /** Times the player's attack, against one enemy who is hit by all of it. */
    double damage(int points) {
        return power(points) * parts.stream().mapToDouble(p -> switch (p) {
            case SkillPart.Strike strike -> strike.all();
            case SkillPart.Drop drop -> drop.damage();
            default -> 0;
        }).sum();
    }
}
