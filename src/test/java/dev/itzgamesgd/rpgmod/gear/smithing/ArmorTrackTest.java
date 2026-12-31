package dev.itzgamesgd.rpgmod.gear.smithing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Decision 0096: what the file of a class's armor says, and what is refused. */
class ArmorTrackTest {
    private static final Path FILE = Path.of("src/main/resources/data/rpgmod/armor/swordsman.json");

    /** The rule that opens it comes with the weapon's own code in the game; another stands in for it here. */
    private static JsonObject file() throws IOException {
        JsonObject file = JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();
        file.add("when", JsonParser.parseString("{\"type\": \"rpgmod:unlocked\", \"unlock\": \"something\"}"));
        return file;
    }

    @Test
    void everyPieceGoesToTenTwiceAndGrowsInLeapsLikeTheWeapon() throws IOException {
        ArmorTrack track = ArmorTrack.parse(file());
        assertEquals(3, track.pieces().size());
        track.pieces().forEach((piece, part) -> {
            assertEquals(List.of(10, 10), part.tiers().stream().map(SmithingTrack.Tier::maxLevel).toList());
            for (SmithingTrack.Tier tier : part.tiers()) {
                for (int level : new int[] {3, 6, 10}) {
                    double leap = tier.amount(level) - tier.amount(level - 1);
                    assertTrue(leap > tier.amount(level - 1) - tier.amount(level - 2) + 0.01, piece + " " + tier.name() + " +" + level + " should be a leap");
                }
            }
        });
    }

    @Test
    void theWholeSetMakesFightsOnlyALittleEasier() throws IOException {
        ArmorTrack track = ArmorTrack.parse(file());
        assertEquals(10, sum(track, Gives.HEALTH, new WeaponState(0, 10, false)), 1.0E-9);
        assertEquals(8, sum(track, Gives.PROTECTION, new WeaponState(0, 10, false)), 1.0E-9);
        assertEquals(20, sum(track, Gives.HEALTH, new WeaponState(1, 10, false)), 1.0E-9);
        assertEquals(15, sum(track, Gives.PROTECTION, new WeaponState(1, 10, false)), 1.0E-9);
    }

    private static double sum(ArmorTrack track, Gives gives, WeaponState state) {
        return track.pieces().entrySet().stream().filter(e -> e.getKey().gives() == gives).mapToDouble(e -> e.getValue().amount(state)).sum();
    }

    @Test
    void aFileWithoutAPieceOrWithOneTooManyIsRefused() throws IOException {
        JsonObject without = file();
        without.getAsJsonObject("pieces").remove("legs");
        assertThrows(IllegalArgumentException.class, () -> ArmorTrack.parse(without));
        JsonObject more = file();
        more.getAsJsonObject("pieces").add("boots", new JsonObject());
        assertThrows(IllegalArgumentException.class, () -> ArmorTrack.parse(more));
    }

    @Test
    void theStateIsReadBackAndANewOneIsEmpty() {
        ArmorState state = ArmorState.NEW.with(Piece.CHEST, new WeaponState(1, 3, false)).with(Piece.HELMET, new WeaponState(2, false));
        var json = ArmorState.CODEC.encodeStart(JsonOps.INSTANCE, state).getOrThrow();
        assertEquals(state, ArmorState.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        assertEquals(WeaponState.NEW, state.of(Piece.LEGS));
        assertEquals(Map.of(), ArmorState.CODEC.parse(JsonOps.INSTANCE, new JsonObject()).getOrThrow().pieces());
    }
}
