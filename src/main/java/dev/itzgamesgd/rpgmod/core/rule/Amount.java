package dev.itzgamesgd.rpgmod.core.rule;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.data.Json;
import net.minecraft.util.RandomSource;

/** How many: {@code 5}, or {@code {"min": 6, "max": 10}} with every number between as likely. */
public record Amount(int min, int max) {
    public Amount {
        if (min < 1 || max < min) throw new IllegalArgumentException("1 <= min <= max is needed, not " + min + " to " + max);
    }

    public static Amount parse(JsonElement element, String where) {
        if (!element.isJsonObject()) {
            int number = Json.integer(element, where);
            return new Amount(number, number);
        }
        Fields fields = Fields.of(element, where);
        Amount amount = new Amount(fields.whole("min", 1, Integer.MAX_VALUE), fields.whole("max", 1, Integer.MAX_VALUE));
        fields.end();
        return amount;
    }

    /** {@code 5}, or {@code 6~10}. */
    public String describe() {
        return min == max ? Integer.toString(min) : min + "~" + max;
    }

    public int roll(RandomSource random) {
        return min == max ? min : min + random.nextInt(max - min + 1);
    }
}
