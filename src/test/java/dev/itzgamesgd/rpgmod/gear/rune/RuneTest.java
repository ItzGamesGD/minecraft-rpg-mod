package dev.itzgamesgd.rpgmod.gear.rune;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Decision 0050: the shipped runes, and what becomes of a player's when they are merged or thrown away. */
class RuneTest {
    private static final Path RESOURCES = Path.of("src/main/resources");

    @Test
    void everyRuneHasItsPictureItsWordsAndItsSkills() throws IOException {
        List<Path> files;
        try (Stream<Path> found = Files.list(RESOURCES.resolve("data/rpgmod/runes"))) {
            files = found.toList();
        }
        assertFalse(files.isEmpty());
        for (Path file : files) {
            Rune rune = Rune.parse(JsonParser.parseString(Files.readString(file)));
            assertTrue(Files.exists(RESOURCES.resolve("assets/rpgmod/textures/gui/sprites/" + rune.icon().getPath() + ".png")), file + " has no picture");
            for (String lang : List.of("ko_kr", "en_us")) {
                assertTrue(Files.readString(RESOURCES.resolve("assets/rpgmod/lang/" + lang + ".json")).contains("\"" + rune.name() + "\""), rune.name() + " in " + lang);
            }
            rune.classes().forEach((classId, each) -> assertFalse(each.skills().isEmpty(), file + " gives " + classId + " no skill"));
        }
    }

    /** The letters of decision 0076. The number in the data and the letter in the name are written apart, so they are held together here. */
    @Test
    void namesEndWithTheLetterOfTheirGrade() throws IOException {
        for (String lang : List.of("ko_kr", "en_us")) {
            JsonObject words = JsonParser.parseString(Files.readString(RESOURCES.resolve("assets/rpgmod/lang/" + lang + ".json"))).getAsJsonObject();
            for (int grade = 1; grade <= 6; grade++) assertEquals("EDCBAS".substring(grade - 1, grade), words.get("grade.rpgmod." + grade).getAsString());
            try (Stream<Path> runes = Files.list(RESOURCES.resolve("data/rpgmod/runes"))) {
                for (Path file : runes.toList()) {
                    JsonObject rune = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                    endsWithGrade(words, rune.get("name").getAsString(), rune.get("grade").getAsInt());
                }
            }
            try (Stream<Path> tracks = Files.list(RESOURCES.resolve("data/rpgmod/smithing"))) {
                for (Path file : tracks.toList()) {
                    var tiers = JsonParser.parseString(Files.readString(file)).getAsJsonObject().getAsJsonArray("tiers");
                    for (int i = 0; i < tiers.size(); i++) endsWithGrade(words, tiers.get(i).getAsJsonObject().get("name").getAsString(), i + 1);
                }
            }
        }
    }

    private static void endsWithGrade(JsonObject words, String name, int grade) {
        String shown = words.get(name).getAsString();
        assertTrue(shown.endsWith(" " + words.get("grade.rpgmod." + grade).getAsString()), name + " is grade " + grade + " but reads " + shown);
    }

    @Test
    void twoOfOneBecomeOneOfTheNext() {
        RuneState three = new RuneState(Map.of("a1", 3), Optional.of("a1"), 4);
        RuneState once = three.merge("a1", "a2", true);
        assertEquals(new RuneState(Map.of("a1", 1, "a2", 1), Optional.of("a1"), 4), once, "one is left to be worn");
        RuneState two = new RuneState(Map.of("a1", 2), Optional.of("a1"), 0);
        assertEquals(Optional.of("a2"), two.merge("a1", "a2", true).worn(), "the last two take the worn one along");
        assertEquals(Optional.empty(), two.merge("a1", "a2", false).worn(), "unless it may not be worn");
        assertEquals(Optional.empty(), new RuneState(Map.of("a1", 2), Optional.empty(), 0).merge("a1", "a2", true).worn(), "nothing puts itself on");
    }

    @Test
    void aRuneThatIsGoneIsNotWorn() {
        RuneState state = new RuneState(Map.of("a1", 1, "b1", 2), Optional.of("a1"), 0);
        assertEquals(Optional.of("a1"), state.add("b1", -1).worn());
        assertEquals(new RuneState(Map.of("b1", 2), Optional.empty(), 0), state.add("a1", -1));
        assertEquals(Optional.empty(), state.wear(Optional.of("c1")).worn());
    }

    @Test
    void brokenRunesAreRefused() {
        for (String text : List.of("{}", "{\"name\": \"n\", \"icon\": \"a:b\", \"grade\": 0, \"classes\": {\"swordsman\": {\"weapon\": \"a:b\", \"skills\": [\"a:b\"]}}}",
                "{\"name\": \"n\", \"icon\": \"a:b\", \"grade\": 1, \"classes\": {}}",
                "{\"name\": \"n\", \"icon\": \"a:b\", \"grade\": 1, \"classes\": {\"swordsman\": {\"weapon\": \"a:b\", \"skils\": []}}}")) {
            assertThrows(IllegalArgumentException.class, () -> Rune.parse(JsonParser.parseString(text)), text);
        }
    }
}
