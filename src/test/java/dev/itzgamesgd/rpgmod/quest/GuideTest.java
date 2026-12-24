package dev.itzgamesgd.rpgmod.quest;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Decision 0034: the objectives' files point to places that exist, in words that exist. */
class GuideTest {
    private static final Path RESOURCES = Path.of("src/main/resources");

    private static JsonElement json(String text) {
        return JsonParser.parseString(text);
    }

    private static String stage(String event, String match) {
        return "{\"category\": \"main\", \"stages\": [{\"text\": \"t\", \"target\": \"p\", \"event\": \"" + event + "\", \"match\": " + match + "}]}";
    }

    @Test
    void everyStagePointsSomewhereAndIsWrittenInBothLanguages() throws IOException {
        String layout = Files.readString(RESOURCES.resolve("data/rpgmod/worldgen/world_preset/rpg.json"));
        List<Path> files;
        try (Stream<Path> paths = Files.list(RESOURCES.resolve("data/rpgmod/quests"))) {
            files = paths.toList();
        }
        assertFalse(files.isEmpty());
        for (Path file : files) {
            for (Guide.Stage stage : Guide.parse(json(Files.readString(file))).stages()) {
                assertTrue(layout.contains("\"id\": \"" + stage.target() + "\""), file + " points to unknown place " + stage.target());
                assertTrue(layout.contains("\"" + stage.value() + "\""), file + " waits for unknown " + stage.value());
                for (String lang : List.of("ko_kr", "en_us")) {
                    assertTrue(json(Files.readString(RESOURCES.resolve("assets/rpgmod/lang/" + lang + ".json"))).getAsJsonObject().has(stage.text()),
                            lang + " is missing " + stage.text());
                }
            }
        }
    }

    @Test
    void aStageEndsOnlyWithItsOwnEvent() {
        Guide.Stage stage = Guide.parse(json(stage("rpgmod:place_entered", "{\"place\": \"a\"}"))).stages().getFirst();
        assertTrue(stage.endsWith("rpgmod:place_entered", "a"));
        assertFalse(stage.endsWith("rpgmod:place_entered", "b"));
        assertFalse(stage.endsWith("rpgmod:region_entered", "a"));
    }

    @Test
    void brokenStagesAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> Guide.parse(json("{\"category\": \"main\", \"stages\": []}")));
        assertThrows(IllegalArgumentException.class, () -> Guide.parse(json(stage("rpgmod:mob_killed", "{\"mob\": \"a\"}"))));
        assertThrows(IllegalArgumentException.class, () -> Guide.parse(json(stage("rpgmod:place_entered", "{\"region\": \"a\"}"))));
        assertThrows(IllegalArgumentException.class, () -> Guide.parse(json(stage("rpgmod:place_entered", "{\"place\": \"a\", \"count\": 3}"))));
    }
}
