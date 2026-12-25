package dev.itzgamesgd.rpgmod.level.growth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.itzgamesgd.rpgmod.core.Stat;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Decision 0048: levels, experience and points, and the shipped file. */
class GrowthTableTest {
    private static final GrowthTable TABLE = new GrowthTable(List.of(10, 20), 3, 1, Map.of(Stat.HEALTH, new GrowthTable.Gain(2, 1)));

    private static GrowthTable shipped() throws IOException {
        return GrowthTable.parse(JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/rpgmod/growth/player.json"))));
    }

    @Test
    void experienceCarriesOverAndStopsAtTheHighestLevel() {
        assertEquals(new GrowthState(1, 9, Map.of()), TABLE.gain(GrowthState.NEW, 9));
        assertEquals(new GrowthState(2, 0, Map.of()), TABLE.gain(GrowthState.NEW, 10));
        assertEquals(new GrowthState(2, 5, Map.of()), TABLE.gain(GrowthState.NEW, 15));
        assertEquals(new GrowthState(3, 0, Map.of()), TABLE.gain(GrowthState.NEW, Integer.MAX_VALUE));
        assertEquals(0, TABLE.needed(3));
    }

    @Test
    void levelsAndPointsAddUp() {
        assertEquals(0, TABLE.points(GrowthState.NEW));
        GrowthState third = TABLE.gain(GrowthState.NEW, 30).spend(Stat.HEALTH).spend(Stat.HEALTH).spend(Stat.MANA);
        assertEquals(3, TABLE.points(third));
        assertEquals(6, TABLE.bonus(third, Stat.HEALTH));
        assertEquals(0, TABLE.bonus(third, Stat.MANA));
        // A file that now gives fewer points than were spent leaves none, not a debt.
        assertEquals(0, new GrowthTable(List.of(10, 20), 1, 1, Map.of()).points(third));
    }

    @Test
    void aStateReadsBackAsItWasSaved() {
        GrowthState state = new GrowthState(4, 7, Map.of(Stat.ATTACK, 3, Stat.MANA_REGEN, 1));
        var saved = GrowthState.CODEC.encodeStart(JsonOps.INSTANCE, state).getOrThrow();
        assertEquals(state, GrowthState.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow());
        assertEquals(GrowthState.NEW, GrowthState.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{}")).getOrThrow());
    }

    @Test
    void everyLevelTakesLongerAndEveryPointGivesSomething() throws IOException {
        GrowthTable table = shipped();
        for (int level = 2; level < table.maxLevel(); level++) {
            assertTrue(table.needed(level) > table.needed(level - 1), "level " + level);
        }
        for (Stat stat : Stat.values()) assertTrue(table.gain(stat).perPoint() > 0, stat.id());
    }

    @Test
    void everythingAGrownPlayerIsToldIsWrittenInBothLanguages() throws IOException {
        for (String lang : List.of("ko_kr", "en_us")) {
            String words = Files.readString(Path.of("src/main/resources/assets/rpgmod/lang/" + lang + ".json"));
            for (Stat stat : Stat.values()) assertTrue(words.contains("\"stat.rpgmod." + stat.id() + "\""), stat + " in " + lang);
        }
    }

    @Test
    void aBrokenFileIsRefused() throws IOException {
        String good = Files.readString(Path.of("src/main/resources/data/rpgmod/growth/player.json"));
        for (String[] change : new String[][] {{"\"mana\"", "\"manna\""}, {"30, 50", "0, 50"}, {"\"points_per_level\": 3", "\"points_per_level\": -1"},
                {"\"per_level\": 2", "\"per_levl\": 2"}}) {
            assertTrue(good.contains(change[0]), change[0]);
            assertThrows(IllegalArgumentException.class, () -> GrowthTable.parse(JsonParser.parseString(good.replace(change[0], change[1]))), change[1]);
        }
    }
}
