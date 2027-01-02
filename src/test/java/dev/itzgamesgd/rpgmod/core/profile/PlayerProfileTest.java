package dev.itzgamesgd.rpgmod.core.profile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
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
        assertEquals(0, old.money("gold"));
        assertEquals(0, old.section(NUMBER));
    }

    @Test
    void theOneMoneyOfVersionTwoBecomesGold() {
        assertEquals(PlayerProfile.EMPTY.withMoney("gold", 350), read(JsonParser.parseString("{\"version\": 2, \"money\": 350}")));
    }

    @Test
    void everythingSurvivesSaving() {
        PlayerProfile before = PlayerProfile.EMPTY.withClass("mage").withMoney("gold", 30).withMoney("sapphire", 2).withUnlock("a").withUnlock("b").withSection(NUMBER, 4);
        PlayerProfile after = read(PlayerProfile.CODEC.encodeStart(JsonOps.INSTANCE, before).getOrThrow());
        assertEquals(30, after.money("gold"));
        assertEquals(2, after.money("sapphire"));
        assertEquals(Set.of("a", "b"), after.unlocks());
        assertEquals(4, after.section(NUMBER));
    }

    @Test
    void forgettingTheClassKeepsTheRest() {
        PlayerProfile left = PlayerProfile.EMPTY.withClass("mage").withKitGiven(true).withMoney("gold", 30).withSection(NUMBER, 4).withoutClass();
        assertEquals(Optional.empty(), left.classId());
        assertEquals(PlayerProfile.EMPTY.withMoney("gold", 30).withSection(NUMBER, 4), left);
    }

    @Test
    void moneyCannotGoBelowZeroAndASectionThatDoesNotReadIsNotSilentlyReset() {
        assertThrows(IllegalArgumentException.class, () -> PlayerProfile.EMPTY.withMoney("gold", -1));
        ProfileSection<String> wrong = new ProfileSection<>("number", Codec.STRING, "");
        assertThrows(IllegalStateException.class, () -> PlayerProfile.EMPTY.withSection(NUMBER, 4).section(wrong));
    }

    @Test
    void oldBeastKillRecordsStillReadCleanly() {
        ProfileSection<Map<String, Integer>> kills = new ProfileSection<>("kills", Codec.unboundedMap(Codec.STRING, Codec.INT), Map.of());
        Map<String, Integer> old = Map.of("rpgmod:shade_wolf", 5, "rpgmod:one_eyed_wolf", 1, "rpgmod:stoneback_boar", 2, "rpgmod:mossear_goblin", 3);
        PlayerProfile saved = PlayerProfile.EMPTY.withSection(kills, old);
        Tag tag = PlayerProfile.CODEC.encodeStart(NbtOps.INSTANCE, saved).getOrThrow();
        PlayerProfile loaded = PlayerProfile.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        assertEquals(old, loaded.section(kills));
    }
}
