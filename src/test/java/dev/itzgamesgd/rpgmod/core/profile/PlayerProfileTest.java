package dev.itzgamesgd.rpgmod.core.profile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Decision 0018, core 1: a profile saved by an older version still reads, and features keep their own part. */
class PlayerProfileTest {
    private static final ProfileSection<Integer> NUMBER = new ProfileSection<>("number", Codec.INT, 0);

    private static PlayerProfile read(JsonElement json) {
        return PlayerProfile.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
    }

    @Test
    void aVersionOneProfileKeepsItsClassAndStartsWithNothing() {
        PlayerProfile old = read(JsonParser.parseString("{\"version\": 1, \"class\": \"swordsman\", \"kit_given\": true}"));
        assertEquals(PlayerProfile.EMPTY.withClass("swordsman").withKitGiven(true), old);
        assertEquals(0, old.money());
        assertEquals(0, old.section(NUMBER));
    }

    @Test
    void everythingSurvivesSaving() {
        PlayerProfile before = PlayerProfile.EMPTY.withClass("mage").withMoney(30).withUnlock("a").withUnlock("b").withSection(NUMBER, 4);
        PlayerProfile after = read(PlayerProfile.CODEC.encodeStart(JsonOps.INSTANCE, before).getOrThrow());
        assertEquals(30, after.money());
        assertEquals(Set.of("a", "b"), after.unlocks());
        assertEquals(4, after.section(NUMBER));
    }

    @Test
    void forgettingTheClassKeepsTheRest() {
        PlayerProfile left = PlayerProfile.EMPTY.withClass("mage").withKitGiven(true).withMoney(30).withSection(NUMBER, 4).withoutClass();
        assertEquals(Optional.empty(), left.classId());
        assertEquals(PlayerProfile.EMPTY.withMoney(30).withSection(NUMBER, 4), left);
    }

    @Test
    void moneyCannotGoBelowZeroAndASectionThatDoesNotReadIsNotSilentlyReset() {
        assertThrows(IllegalArgumentException.class, () -> PlayerProfile.EMPTY.withMoney(-1));
        ProfileSection<String> wrong = new ProfileSection<>("number", Codec.STRING, "");
        assertThrows(IllegalStateException.class, () -> PlayerProfile.EMPTY.withSection(NUMBER, 4).section(wrong));
    }
}
