package dev.itzgamesgd.rpgmod.combat.skill;

import dev.itzgamesgd.rpgmod.core.data.Fields;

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
     */
    record Chain(double damage, int jumps, double reach) implements SkillMark {
    }

    static SkillMark parse(Fields fields) {
        String type = fields.text("type");
        SkillMark mark = switch (type) {
            case "burn" -> new Burn(fields.number("damage", 0, 100), fields.whole("seconds", 1, 60));
            case "chain" -> new Chain(fields.number("damage", 0, 100), fields.whole("jumps", 1, 20), fields.number("reach", 0.5, 16));
            default -> throw new IllegalArgumentException(fields.at("type") + " must be burn or chain, not " + type);
        };
        fields.end();
        return mark;
    }
}
