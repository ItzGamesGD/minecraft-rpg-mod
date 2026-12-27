package dev.itzgamesgd.rpgmod.npc;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Decision 0029: everything an npc says and wears exists. */
class NpcFilesTest {
    private static final Path RESOURCES = Path.of("src/main/resources");

    private static JsonElement json(String text) {
        return JsonParser.parseString(text);
    }

    private static List<JsonElement> files(String folder) throws IOException {
        List<JsonElement> found = new ArrayList<>();
        try (Stream<Path> paths = Files.list(RESOURCES.resolve("data/rpgmod/" + folder))) {
            for (Path path : paths.toList()) found.add(TownsfolkFilesTest.withoutConditions(json(Files.readString(path))));
        }
        return found;
    }

    @Test
    void everyLineIsWrittenInBothLanguages() throws IOException {
        List<String> keys = new ArrayList<>();
        for (JsonElement file : files("dialogues")) {
            Dialogue dialogue = Dialogue.parse(file);
            dialogue.text().forEach(line -> keys.add(line.text()));
            for (Dialogue.Option option : dialogue.options()) {
                keys.add(option.label());
                option.say().ifPresent(keys::add);
            }
        }
        for (JsonElement file : files("npcs")) keys.add(NpcDefinition.parse(file).name());
        for (String lang : List.of("ko_kr", "en_us")) {
            JsonObject lines = json(Files.readString(RESOURCES.resolve("assets/rpgmod/lang/" + lang + ".json"))).getAsJsonObject();
            for (String key : keys) assertTrue(lines.has(key), lang + " is missing " + key);
        }
    }

    @Test
    void everySkinIsThere() throws IOException {
        for (JsonElement file : files("npcs")) {
            NpcDefinition.parse(file).skin().ifPresent(skin ->
                    assertTrue(Files.exists(RESOURCES.resolve("assets/rpgmod/textures/entity/npc/" + skin + ".png")), "no skin " + skin));
        }
    }

    @Test
    void anOptionDoesOneThing() {
        assertThrows(IllegalArgumentException.class, () -> Dialogue.parse(json("{\"text\": \"a\", \"options\": [{\"label\": \"b\"}]}")));
        assertThrows(IllegalArgumentException.class,
                () -> Dialogue.parse(json("{\"text\": \"a\", \"options\": [{\"label\": \"b\", \"say\": \"c\", \"action\": \"d:e\"}]}")));
    }
}
