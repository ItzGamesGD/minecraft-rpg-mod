package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * One thing somebody of the story does (decision 0081). A list of them is done one after the other:
 *
 * <pre>{@code
 * {"go": [3, -40], "speed": 0.1}                          // on foot; 0.2 and more is running
 * {"wait": 40}                                            // ticks
 * {"look": [0, -60]}   {"look": "player"}                 // turns there
 * {"swing": 3, "every": 12, "breaks": "minecraft:dirt"}   // with the arm; optionally bits of something fly from the ground before them
 * {"hop": 2}
 * {"pose": "crouches"}                                    // until another one, see Pose
 * {"feels": "afraid"}                                     // see Mood
 * {"rustle": [6, -44]}                                    // something moves in the leaves there
 * {"gone": true}                                          // as soon as they are out of sight, until their condition has been false once
 * {"gone": "leaves"}                                      // the same, but at once and in a swirl of leaves
 * }</pre>
 */
sealed interface Act {
    /** A spot in the plan of whatever they belong to: north up, front south. A whole number is the middle of a column. */
    record Spot(double x, double z) {
        static Spot parse(JsonElement element, String where) {
            if (!element.isJsonArray() || element.getAsJsonArray().size() != 2) throw new IllegalArgumentException(where + " must be [x, z]");
            return new Spot(element.getAsJsonArray().get(0).getAsDouble(), element.getAsJsonArray().get(1).getAsDouble());
        }
    }

    enum Pose {
        STANDS, CROUCHES, LIES;

        static Pose parse(String name, String where) {
            return choice(Pose.class, name, where);
        }
    }

    enum Mood { HAPPY, ANGRY, AFRAID, SAD }

    record Go(Spot to, double speed) implements Act {
    }

    record Wait(int ticks) implements Act {
    }

    /** @param at empty for whoever sees them */
    record Look(Optional<Spot> at) implements Act {
    }

    record Swing(int times, int every, Optional<String> breaks) implements Act {
    }

    record Hop(int times) implements Act {
    }

    record Take(Pose pose) implements Act {
    }

    record Feel(Mood mood) implements Act {
    }

    record Rustle(Spot at) implements Act {
    }

    /** @param leaves whether even someone who looks sees them go */
    record Gone(boolean leaves) implements Act {
    }

    static List<Act> parse(List<JsonElement> elements, String where) {
        List<Act> acts = new ArrayList<>();
        for (JsonElement element : elements) acts.add(parse(element, where + "[" + acts.size() + "]"));
        return List.copyOf(acts);
    }

    private static Act parse(JsonElement element, String where) {
        Fields fields = Fields.of(element, where);
        List<Act> found = new ArrayList<>();
        if (fields.has("go")) found.add(new Go(Spot.parse(fields.get("go"), fields.at("go")), fields.has("speed") ? fields.number("speed", 0.02, 0.4) : 0.1));
        if (fields.has("wait")) found.add(new Wait(fields.whole("wait", 1, 12000)));
        if (fields.has("look")) found.add(new Look(fields.get("look").isJsonArray() ? Optional.of(Spot.parse(fields.get("look"), fields.at("look"))) : player(fields)));
        if (fields.has("swing")) found.add(new Swing(fields.whole("swing", 1, 100), fields.has("every") ? fields.whole("every", 4, 200) : 12, fields.optionalText("breaks")));
        if (fields.has("hop")) found.add(new Hop(fields.whole("hop", 1, 20)));
        if (fields.has("pose")) found.add(new Take(Pose.parse(fields.text("pose"), fields.at("pose"))));
        if (fields.has("feels")) found.add(new Feel(choice(Mood.class, fields.text("feels"), fields.at("feels"))));
        if (fields.has("rustle")) found.add(new Rustle(Spot.parse(fields.get("rustle"), fields.at("rustle"))));
        if (fields.has("gone")) {
            String how = fields.get("gone").getAsString();
            if (!how.equals("true") && !how.equals("leaves")) throw new IllegalArgumentException(fields.at("gone") + " can only be true or leaves");
            found.add(new Gone(how.equals("leaves")));
        }
        fields.end();
        if (found.size() != 1) throw new IllegalArgumentException(where + " must be exactly one thing to do");
        return found.getFirst();
    }

    private static Optional<Spot> player(Fields fields) {
        if (!fields.text("look").equals("player")) throw new IllegalArgumentException(fields.at("look") + " must be [x, z] or player");
        return Optional.empty();
    }

    static <E extends Enum<E>> E choice(Class<E> all, String name, String where) {
        for (E one : all.getEnumConstants()) if (one.name().toLowerCase(java.util.Locale.ROOT).equals(name)) return one;
        throw new IllegalArgumentException(where + " cannot be " + name);
    }

    /** Reports what does not exist. */
    static void check(List<Act> acts, Consumer<String> problem) {
        for (Act act : acts) if (act instanceof Swing(int times, int every, Optional<String> breaks)) breaks.ifPresent(block -> Prop.check(block, problem));
    }
}
