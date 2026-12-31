package dev.itzgamesgd.rpgmod.gear.bosscore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingTrack;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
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
    void theSmithTakesNothingWhereTheFileSaysNothing() {
        String core = "{\"grade\": 1, %s\"power\": {\"type\": \"steady\", \"every\": 5}}";
        assertEquals(SmithingTrack.Cost.NONE, BossCore.parse(JsonParser.parseString(core.formatted(""))).forging());
        SmithingTrack.Cost cost = BossCore.parse(JsonParser.parseString(core.formatted("\"forging\": {\"money\": {\"gold\": 5}, \"materials\": {\"steel\": 2}}, "))).forging();
        assertEquals(new SmithingTrack.Cost(Map.of("gold", 5), Map.of("steel", 2)), cost);
    }

    /** Whoever wears one is seen with it, and the windows have its picture. */
    @Test
    void everyCoreHasItsOrnamentAndItsPicture() throws IOException {
        try (Stream<Path> all = Files.list(RESOURCES.resolve("data/rpgmod/cores"))) {
            for (Path file : all.toList()) {
                String core = file.getFileName().toString();
                for (String made : List.of("worn_cores/" + core, "models/item/core_" + core, "items/core_" + core)) {
                    assertTrue(Files.exists(RESOURCES.resolve("assets/rpgmod/" + made)), made + " is missing: run tools/items/cores.py");
                }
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
    void onlyAForgedCoreIsSetAndTheStateIsReadBack() {
        CoreState state = CoreState.NONE.with("b").with("a").with("b");
        assertEquals(List.of("a", "b"), state.owned());
        assertEquals(Optional.empty(), state.set(Optional.of("a")).set(), "the smith comes first");
        assertEquals(List.of("a"), state.forged("a").forged("a").forged("c").forged(), "and works only what is owned");
        CoreState set = state.forged("a").set(Optional.of("a"));
        assertEquals(Optional.of("a"), set.set());
        assertEquals(set, CoreState.CODEC.parse(JsonOps.INSTANCE, CoreState.CODEC.encodeStart(JsonOps.INSTANCE, set).getOrThrow()).getOrThrow());
        assertEquals(CoreState.NONE, CoreState.CODEC.parse(JsonOps.INSTANCE, new JsonObject()).getOrThrow());
    }
}
