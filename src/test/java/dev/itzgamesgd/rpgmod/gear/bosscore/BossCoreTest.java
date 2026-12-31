package dev.itzgamesgd.rpgmod.gear.bosscore;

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
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Decision 0097: what the files of the boss cores say, and what a player keeps. */
class BossCoreTest {
    private static final Path RESOURCES = Path.of("src/main/resources");

    @Test
    void everyCoreSaysWhatItDoesInBothLanguages() throws IOException {
        List<Path> files;
        try (Stream<Path> all = Files.list(RESOURCES.resolve("data/rpgmod/cores"))) {
            files = all.sorted().toList();
        }
        assertEquals(4, files.size());
        for (Path file : files) {
            String id = file.getFileName().toString().replace(".json", "");
            JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            // Its condition may come with another feature, which is not there in a test.
            json.remove("earned_when");
            BossCore core = BossCore.parse(json);
            for (String language : List.of("ko_kr", "en_us")) {
                JsonObject texts = JsonParser.parseString(Files.readString(RESOURCES.resolve("assets/rpgmod/lang/" + language + ".json"))).getAsJsonObject();
                assertTrue(texts.has("core.rpgmod." + id), id + " has no name in " + language);
                String about = texts.get("core.rpgmod." + id + ".about").getAsString();
                assertEquals(core.power().numbers().length, about.split("%s", -1).length - 1, id + " in " + language + " should name each of its numbers");
            }
        }
    }

    @Test
    void anUnknownPowerOrNumberIsRefused() {
        for (String power : List.of("{\"type\": \"attack\", \"more\": 1}", "{\"type\": \"steady\", \"every\": 0}", "{\"type\": \"steady\", \"every\": 5, \"less\": 1}")) {
            assertThrows(IllegalArgumentException.class, () -> BossCore.parse(JsonParser.parseString("{\"grade\": 1, \"power\": " + power + "}")), power);
        }
    }

    @Test
    void onlyAnOwnedCoreIsSetAndTheStateIsReadBack() {
        CoreState state = CoreState.NONE.with("b").with("a").with("b");
        assertEquals(List.of("a", "b"), state.owned());
        assertEquals(Optional.empty(), state.set(Optional.of("c")).set());
        CoreState set = state.set(Optional.of("a"));
        assertEquals(set, CoreState.CODEC.parse(JsonOps.INSTANCE, CoreState.CODEC.encodeStart(JsonOps.INSTANCE, set).getOrThrow()).getOrThrow());
        assertEquals(CoreState.NONE, CoreState.CODEC.parse(JsonOps.INSTANCE, new JsonObject()).getOrThrow());
    }
}
