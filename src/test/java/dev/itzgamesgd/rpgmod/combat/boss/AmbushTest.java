package dev.itzgamesgd.rpgmod.combat.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Decision 0067: whoever lies in wait has something to say in both languages, and a road, a rescuer and a quest. */
class AmbushTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path DATA = RESOURCES.resolve("data/rpgmod");

    private static JsonElement read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file));
    }

    @Test
    void whatTheFilesNameExists() throws IOException {
        String layout = Files.readString(DATA.resolve("worldgen/world_preset/rpg.json"));
        StringBuilder quests = new StringBuilder();
        try (Stream<Path> files = Files.list(DATA.resolve("quests"))) {
            for (Path file : files.toList()) quests.append(read(file));
        }
        try (Stream<Path> files = Files.list(DATA.resolve("ambushes"))) {
            for (Path file : files.toList()) {
                String id = file.getFileName().toString().replace(".json", "");
                Ambush ambush = Ambush.parse(read(file));
                for (String lang : List.of("ko_kr", "en_us")) {
                    JsonObject texts = read(RESOURCES.resolve("assets/rpgmod/lang/" + lang + ".json")).getAsJsonObject();
                    for (String text : ambush.texts()) assertTrue(texts.has(text), lang + " has no " + text);
                }
                for (String named : List.of(ambush.trail(), ambush.rescue().place())) assertTrue(layout.contains("\"id\": \"" + named + "\""), id + " names unknown " + named);
                assertTrue(Files.exists(DATA.resolve("npcs/" + ambush.rescue().npc() + ".json")), id + " names an unknown npc");
                assertTrue(quests.toString().contains("\"ambush\":\"" + id + "\""), "no quest waits for " + id);
            }
        }
    }

    @Test
    void aFileThatSaysTooLittleOrTooMuchIsRefused() throws IOException {
        JsonObject whole = read(DATA.resolve("ambushes/bandit_chief.json")).getAsJsonObject();
        assertEquals(2, Ambush.parse(whole).count());
        for (String field : List.copyOf(whole.keySet())) {
            JsonObject less = whole.deepCopy();
            less.remove(field);
            assertThrows(IllegalArgumentException.class, () -> Ambush.parse(less), "without " + field);
        }
        JsonObject more = whole.deepCopy();
        more.getAsJsonObject("rescue").addProperty("nmae", "x");
        assertThrows(IllegalArgumentException.class, () -> Ambush.parse(more));
        assertFalse(Ambush.parse(whole).wins().isEmpty());
    }
}
