package dev.itzgamesgd.rpgmod.gear.smithing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Decision 0021: what a smithing file says, and what is refused. */
class SmithingTrackTest {
    private static final Path RESOURCES = Path.of("src/main/resources");

    private static SmithingTrack parse(String json) {
        return SmithingTrack.parse(JsonParser.parseString(json));
    }

    private static String step(double attack) {
        return "{\"attack\": " + attack + ", \"money\": 5, \"materials\": {\"iron_scrap\": 2}}";
    }

    @Test
    void theSwordGoesToTen() throws IOException {
        SmithingTrack track = parse(Files.readString(RESOURCES.resolve("data/rpgmod/smithing/swordsman.json")));
        assertEquals(10, track.maxLevel());
    }

    @Test
    void attackIsTheTotalOfTheLevelAndACrackReplacesIt() {
        SmithingTrack track = parse("{\"cracked_attack\": -2, \"steps\": [" + step(1) + "," + step(2.5) + "]}");
        assertEquals(new SmithingTrack.Step(1, 5, Map.of("iron_scrap", 2)), track.next(0));
        assertEquals(0, track.attack(WeaponState.NEW));
        assertEquals(1, track.attack(new WeaponState(1, false)));
        assertEquals(2.5, track.attack(new WeaponState(2, false)));
        assertEquals(-2, track.attack(new WeaponState(2, true)));
        assertEquals(2.5, track.attack(new WeaponState(9, false)), "a level above a shortened track counts as its last");
    }

    @Test
    void brokenTracksAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> parse("{\"steps\": [" + step(1) + "]}"));
        assertThrows(IllegalArgumentException.class, () -> parse("{\"cracked_attack\": 1, \"steps\": [" + step(1) + "]}"));
        assertThrows(IllegalArgumentException.class, () -> parse("{\"cracked_attack\": -1, \"steps\": []}"));
        assertThrows(IllegalArgumentException.class, () -> parse("{\"cracked_attack\": -1, \"steps\": [" + step(2) + "," + step(2) + "]}"));
        assertThrows(IllegalArgumentException.class, () -> parse("{\"cracked_attack\": -1, \"steps\": [{\"attack\": 1, \"money\": -1, \"materials\": {}}]}"));
        assertThrows(IllegalArgumentException.class, () -> parse("{\"cracked_attack\": -1, \"steps\": [{\"attack\": 1, \"money\": 1, \"materials\": {\"iron_scrap\": 0}}]}"));
    }

    @Test
    void aCostThatIsNotAWholeNumberIsRefusedNotCut() {
        for (String cost : new String[] {"\"money\": 50.9, \"materials\": {}", "\"money\": -0.5, \"materials\": {}",
                "\"money\": 5, \"materials\": {\"iron_scrap\": 2.5}", "\"money\": \"many\", \"materials\": {}"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> parse("{\"cracked_attack\": -1, \"steps\": [{\"attack\": 1, " + cost + "}]}"), cost);
        }
    }

    @Test
    void everyMessageAndMaterialHasAKoreanAndAnEnglishName() throws IOException {
        for (String language : new String[] {"ko_kr", "en_us"}) {
            JsonObject lang = JsonParser.parseString(Files.readString(RESOURCES.resolve("assets/rpgmod/lang/" + language + ".json"))).getAsJsonObject();
            for (Smithing.Outcome outcome : Smithing.Outcome.values()) {
                if (outcome == Smithing.Outcome.DONE) continue;
                String key = "message.rpgmod.smith." + outcome.name().toLowerCase(java.util.Locale.ROOT);
                assertTrue(lang.has(key), language + " is missing " + key);
            }
            try (Stream<Path> files = Files.list(RESOURCES.resolve("data/rpgmod/materials"))) {
                for (Path file : files.toList()) {
                    String key = JsonParser.parseString(Files.readString(file)).getAsJsonObject().get("name").getAsString();
                    assertTrue(lang.has(key), language + " is missing " + key);
                }
            }
        }
    }
}
