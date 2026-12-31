package dev.itzgamesgd.rpgmod.gear.smithing;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * How the armor of one class grows, a file of {@code data/rpgmod/armor/} named after the class (decision 0096).
 *
 * @param when    what has to be so before the smith touches armor
 * @param message translation key of what the player is told until then
 */
public record ArmorTrack(Condition when, String message, Map<Piece, Part> pieces) {
    /** @param tiers their amounts are percent of what the {@link Piece} gives */
    public record Part(List<SmithingTrack.Tier> tiers) implements Ladder {
        public Part {
            tiers = List.copyOf(tiers);
        }
    }

    public ArmorTrack {
        pieces = Map.copyOf(pieces);
    }

    /** Reads a track. Throws {@link IllegalArgumentException} with a readable reason. */
    public static ArmorTrack parse(JsonElement element) {
        Fields fields = Fields.of(element, "armor");
        Condition when = Rules.condition(fields.get("when"), fields.at("when"));
        String message = fields.text("message");
        Fields given = Fields.of(fields.get("pieces"), fields.at("pieces"));
        Map<Piece, Part> pieces = new EnumMap<>(Piece.class);
        for (Piece piece : Piece.values()) {
            if (!piece.armor()) continue;
            Fields part = Fields.of(given.get(piece.getSerializedName()), given.at(piece.getSerializedName()));
            // More than half of the damage gone would be another game.
            pieces.put(piece, new Part(SmithingTrack.tiers(part, "amount", 50, false)));
            part.end();
        }
        given.end();
        fields.end();
        return new ArmorTrack(when, message, pieces);
    }
}
