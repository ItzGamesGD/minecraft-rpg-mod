package dev.itzgamesgd.rpgmod.combat.fight;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;

/**
 * How a fighter moves for an {@link Attack}, from one tick of it to another.
 *
 * @param blocks how far in all; for {@link Way#BEHIND} how far behind them it stands
 * @param height of a leap; 0 stays on the ground
 */
public record Step(int from, int to, Way way, double blocks, double height) {
    public enum Way {
        /** Along the line of its next blow. */
        AHEAD,
        /** To where the target stands as it begins, and no farther. */
        TARGET,
        /** After the target, wherever that goes. */
        FOLLOW,
        /** Away from the target. */
        BACK,
        /** All at once behind their back. */
        BEHIND;

        private static Way parse(Fields fields) {
            String name = fields.text("way");
            for (Way way : values()) if (way.name().toLowerCase(java.util.Locale.ROOT).equals(name)) return way;
            throw new IllegalArgumentException(fields.at("way") + " cannot be " + name);
        }
    }

    static Step parse(JsonElement element, String where) {
        Fields fields = Fields.of(element, where);
        Way way = Way.parse(fields);
        int from = fields.whole("from", 1, Attack.LONGEST);
        Step step = new Step(from, way == Way.BEHIND ? from : fields.whole("to", from + 1, Attack.LONGEST), way, fields.number("blocks", 0.5, 24),
                fields.has("height") ? fields.number("height", 0, 4) : 0);
        fields.end();
        return step;
    }
}
