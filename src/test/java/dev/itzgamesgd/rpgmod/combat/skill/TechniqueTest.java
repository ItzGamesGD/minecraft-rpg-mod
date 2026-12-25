package dev.itzgamesgd.rpgmod.combat.skill;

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
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Decision 0073: the files of what the sword does by itself. */
class TechniqueTest {
    private static final Path RESOURCES = Path.of("src/main/resources");

    private static Technique parse(String json) {
        return Technique.parse(JsonParser.parseString(json));
    }

    @Test
    void everyTechniqueCanBeReadAndIsExplainedInBothLanguages() throws IOException {
        List<Path> files;
        try (Stream<Path> paths = Files.list(RESOURCES.resolve("data/rpgmod/techniques"))) {
            files = paths.toList();
        }
        assertFalse(files.isEmpty());
        for (Path file : files) {
            parse(Files.readString(file));
            String key = "technique.rpgmod." + file.getFileName().toString().replace(".json", "");
            for (String language : List.of("ko_kr", "en_us")) {
                JsonObject lines = JsonParser.parseString(Files.readString(RESOURCES.resolve("assets/rpgmod/lang/" + language + ".json"))).getAsJsonObject();
                assertTrue(lines.has(key) && lines.has(key + ".about"), language + " is missing " + key);
            }
        }
    }

    /** The text says 10%. */
    @Test
    void theLastBlowIsForATenth() throws IOException {
        assertEquals(0.1, ((Technique.NearlyDead) parse(Files.readString(RESOURCES.resolve("data/rpgmod/techniques/last_blow.json")))).below());
    }

    @Test
    void whatCannotBeIsRefused() {
        for (String broken : new String[] {"{\"on\": \"second_strike\", \"parts\": []}", "{\"on\": \"nearly_dead\", \"below\": 0.1}",
                "{\"on\": \"nearly_dead\", \"below\": 0.1, \"damage\": 3, \"parts\": []}",
                "{\"on\": \"third_strike\", \"parts\": [{\"type\": \"dash\", \"ticks\": 4, \"distance\": 4}]}",
                "{\"on\": \"third_strike\", \"parts\": [{\"type\": \"wave\", \"ticks\": 4, \"distance\": 4}]}"}) {
            assertThrows(IllegalArgumentException.class, () -> parse(broken), broken);
        }
    }
}
