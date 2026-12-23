package dev.itzgamesgd.rpgmod.core.data;

import com.google.gson.JsonElement;

/** Reads values from content files strictly, so a typo is reported and not quietly bent into something that works. */
public final class Json {
    private Json() {
    }

    /** A whole number. Gson alone would cut 50.9 down to 50. */
    public static int integer(JsonElement value, String where) {
        try {
            return value.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException | IllegalStateException | NumberFormatException | UnsupportedOperationException e) {
            throw new IllegalArgumentException(where + " must be a whole number, not " + value);
        }
    }
}
