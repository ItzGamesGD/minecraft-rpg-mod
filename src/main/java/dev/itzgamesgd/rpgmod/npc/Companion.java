package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.resources.Identifier;

/**
 * Someone of the story whom a player gets to know (decision 0085), read from {@code data/rpgmod/companions/<person>.json}:
 * they can be talked with wherever they turn up, and have a word for what happens while they are with the player.
 *
 * <pre>{@code
 * {
 *   "skin": "young_man",                  // optional: a picture of textures/entity/npc, if it does not have their name
 *   "dialogue": "young_man",              // a file of dialogues: what they say and can be asked when there is nothing else
 *   "reacts": {                           // all optional, see On; lists of Lines, of which one that fits is said
 *     "won": ["say.rpgmod.young_man.won.0", {"text": "...", "when": {...}}]
 *   }
 * }
 * }</pre>
 */
record Companion(Optional<String> skin, Identifier dialogue, Map<On, List<Line>> reacts) {
    /** What they have a word for, and for how many ticks they do not say anything about the same again. */
    enum On {
        /** Whoever was after the player is beaten. */
        WON(20 * 100),
        /** Somebody they are no match for is after the player. */
        STRONG(20 * 90),
        /** And is beaten. */
        BEATEN(0),
        /** The player is nearly down. */
        HURT(20 * 60),
        /** The player has become stronger. */
        LEVEL(0),
        /** The player wakes up where they carried them. */
        FELL(0),
        /** The player goes where they do not go along. */
        STAYS(20 * 240);

        final int rests;

        On(int rests) {
            this.rests = rests;
        }
    }

    static Companion parse(JsonElement element) {
        Fields fields = Fields.of(element, "companion");
        Map<On, List<Line>> reacts = new EnumMap<>(On.class);
        if (fields.has("reacts")) {
            if (!(fields.get("reacts") instanceof JsonObject all)) throw new IllegalArgumentException("reacts must be an object");
            Fields to = Fields.of(all, "reacts");
            for (On on : On.values()) {
                String name = on.name().toLowerCase(Locale.ROOT);
                if (to.has(name)) reacts.put(on, Line.parse(to.list(name), to.at(name)));
            }
            to.end();
        }
        Companion companion = new Companion(fields.optionalText("skin"), RpgIds.id(fields.text("dialogue")), reacts);
        fields.end();
        return companion;
    }

    List<Line> reacts(On on) {
        return reacts.getOrDefault(on, List.of());
    }

    void check(Consumer<String> problem) {
        if (!DataFolders.has("dialogues", dialogue)) problem.accept("says unknown dialogue " + dialogue);
        reacts.values().stream().flatMap(List::stream).forEach(line -> line.check(problem));
        reacts.values().stream().flatMap(List::stream).map(Line::toward).flatMap(Optional::stream).findAny().ifPresent(toward -> problem.accept("points somewhere, which only townsfolk do"));
    }
}
