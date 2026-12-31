package dev.itzgamesgd.rpgmod.combat.skill;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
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
 *     { "type": "motion", "name": "smash", "ticks": 16, "strike": 8 },     // or "strikes": [6, 12]     // how the body goes through it ({@link SkillMotion}); without one the arm just swings
 *     { "type": "dash", "ticks": 6, "distance": 6 },
 *     { "type": "leap", "ticks": 8, "distance": 3.5, "height": 1.3 },      // at whom the player looks at
 *     { "type": "strike", "at": 1, "ticks": 6, "reach": 2, "angle": 200, "damage": 1.5, "knockback": 0.3, "most": 1,
 *       "marks": [ { "type": "burn", "damage": 0.2, "seconds": 3 } ] },   // {@link SkillMark}; both may be left out
 *     { "type": "cut", "at": 6, "reach": 2.5, "angle": 200, "tilt": 20, "color": "#FFDC82" },     // a crescent of light
 *     { "type": "drop", "at": 6, "ticks": 8, "ahead": 2, "reach": 5, "damage": 2, "item": "rpgmod:sky_sword", "size": 2.6, "color": "#E6F0FF" },
 *     { "type": "wave", "at": 5, "ticks": 7, "distance": 8, "width": 1.8, "ways": 3, "apart": 24, "damage": 1.2, "color": "#FFC800", "look": "blade_lightning" },
 *     { "type": "fire", "at": 6, "lasts": 100, "reach": 5, "angle": 110, "damage": 0.12, "spreads": 0.35 },     // each half second in it, and when one in it is struck
 *     { "type": "charge", "at": 8, "blows": 4, "seconds": 8, "damage": 0.6, "grows": 0.25 },                    // the next blows of the sword
 *     { "type": "show", "name": "pillars", "at": 16, "reach": 5, "count": 9, "color": "#FF8A3C", "look": "pillar_fire" },
 *     { "type": "field", "at": 6, "look": "mist", "lasts": 140, "reach": 5, "angle": 360, "every": 20, "damage": 0.2, "speed": 0.25, "marks": [ … ] },     // or "ice"; "gale" with "follows": true goes along
 *     { "type": "pull", "at": 2, "ticks": 9, "reach": 7, "angle": 110, "ahead": 2.2, "speed": 0.6, "color": "#62E09A" },     // enemies come to a spot; with "aims": true to where the player looks
 *     { "type": "rise", "ticks": 60, "height": 4.5, "slow": 0.3 },                 // up into the air, and slowly down
 *     { "type": "dive", "ticks": 14, "speed": 1.6 },                               // to where they look, and what comes after it comes when they land
 *     { "type": "slam", "at": 8, "ahead": 1.4, "reach": 1.6, "color": "#E6F0FF" },
 *     { "type": "look", "at": 6, "particle": "minecraft:crit", "reach": 1.5, "angle": 90, "count": 3 },
 *     { "type": "sound", "sound": "minecraft:entity.player.attack.sweep", "volume": 1, "pitch": 0.9 }
 *   ],
 *   "again": [ … ]                         // more parts, which take the place of those if the key is pressed a second time before they are over
 * }
 * }</pre>
 */
record Skill(String name, Identifier icon, int mana, int cooldownTicks, double damagePerPoint, List<SkillPart> parts, List<SkillPart> again) {
    Skill {
        parts = List.copyOf(parts);
        again = List.copyOf(again);
    }

    static Skill parse(JsonElement json) {
        Fields fields = Fields.of(json, "skill");
        Skill skill = new Skill(fields.text("name"), Identifier.parse(fields.text("icon")), fields.whole("mana", 0, 10000),
                (int) Math.round(fields.number("cooldown", 0, 3600) * 20), fields.number("damage_per_point", 0, 10), parts(fields, "parts"), fields.has("again") ? parts(fields, "again") : List.of());
        fields.end();
        return skill;
    }

    private static List<SkillPart> parts(Fields fields, String name) {
        List<SkillPart> parts = new ArrayList<>();
        for (JsonElement part : fields.list(name)) parts.add(SkillPart.parse(Fields.of(part, fields.at(name) + "[" + parts.size() + "]")));
        return parts;
    }

    /** All of them, of both presses. */
    List<SkillPart> all() {
        return Stream.concat(parts.stream(), again.stream()).toList();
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

    /** Times the player's attack, against one enemy who is hit by all of it, after both presses. A new fire takes the place of the old one, so only the strongest counts. */
    double damage(int points) {
        double burns = 0;
        double blows = 0;
        for (SkillPart part : all()) {
            burns = Math.max(burns, SkillMark.damage(switch (part) {
                case SkillPart.Strike strike -> strike.marks();
                case SkillPart.Wave wave -> wave.marks();
                case SkillPart.Charge charge -> charge.marks();
                default -> List.of();
            }));
            blows += switch (part) {
                case SkillPart.Strike strike -> strike.damage();
                case SkillPart.Wave wave -> wave.damage();
                case SkillPart.Drop drop -> drop.damage();
                case SkillPart.Field field -> field.all();
                case SkillPart.Charge charge -> charge.all();
                default -> 0;
            };
        }
        return power(points) * (blows + burns);
    }
}
