package dev.itzgamesgd.rpgmod.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Decision 0036: the quest files point to what exists, in words that exist, and a broken one is refused. */
class QuestTest {
    private static final Path RESOURCES = Path.of("src/main/resources");

    /** Another feature's part, which adds itself when the mod starts. */
    @BeforeAll
    static void parts() {
        Rules.effect("rpgmod:give_experience", fields -> {
            fields.get("amount");
            return ctx -> { };
        });
        Rules.effect("rpgmod:give_rune", fields -> {
            fields.get("rune");
            return ctx -> { };
        });
    }

    private static JsonElement json(String text) {
        return JsonParser.parseString(text);
    }

    /** A quest of one stage. {@code rest} is what follows its text and target. */
    private static Quest quest(String rest) {
        return Quest.parse(json("{\"category\": \"main\", \"order\": 1, \"name\": \"n\", \"stages\": [{\"text\": \"t\", \"target\": \"p\", " + rest + "}]}"));
    }

    private static void refused(String rest) {
        assertThrows(IllegalArgumentException.class, () -> quest(rest), rest);
    }

    @Test
    void everyStagePointsSomewhereAndIsWrittenInBothLanguages() throws IOException {
        String layout = Files.readString(RESOURCES.resolve("data/rpgmod/worldgen/world_preset/rpg.json"));
        List<Path> files;
        try (Stream<Path> paths = Files.list(RESOURCES.resolve("data/rpgmod/quests"))) {
            files = paths.toList();
        }
        assertFalse(files.isEmpty());
        List<String> keys = new ArrayList<>();
        for (Path file : files) {
            Quest quest = Quest.parse(json(Files.readString(file)));
            keys.add(quest.name());
            for (Quest.Stage stage : quest.stages()) {
                keys.add(stage.text());
                stage.again().ifPresent(keys::add);
                keys.addAll(stage.lines().values());
                // Npcs, mobs and materials are checked when the game loads the files.
                switch (stage.target()) {
                    case Quest.Target.Place(String id) -> assertTrue(layout.contains("\"id\": \"" + id + "\""), file + " points to unknown place " + id);
                    case Quest.Target.Trail(String id, int at) -> assertTrue(layout.contains("\"id\": \"" + id + "\""), file + " points to unknown road " + id);
                    case Quest.Target.Npc npc -> { }
                }
                for (String field : List.of("place", "region")) {
                    String value = stage.match().get(field);
                    if (value != null) assertTrue(layout.contains("\"" + value + "\""), file + " waits for unknown " + value);
                }
                String mob = stage.match().getOrDefault("mob", "");
                if (mob.startsWith("#rpgmod:")) {
                    assertTrue(Files.exists(RESOURCES.resolve("data/rpgmod/tags/entity_type/" + mob.substring(8) + ".json")), file + " waits for unknown " + mob);
                }
            }
        }
        for (String lang : List.of("ko_kr", "en_us")) {
            JsonObject lines = json(Files.readString(RESOURCES.resolve("assets/rpgmod/lang/" + lang + ".json"))).getAsJsonObject();
            for (String key : keys) assertTrue(lines.has(key), lang + " is missing " + key);
        }
    }

    @Test
    void onlyAFightCanBeTriedAgain() {
        refused("\"event\": \"rpgmod:place_entered\", \"match\": {\"place\": \"a\"}, \"again\": \"x\"");
        Quest.Stage stage = quest("\"event\": \"rpgmod:mob_killed\", \"match\": {\"mob\": \"a\"}, \"again\": \"x\", "
                + "\"effects\": [{\"type\": \"rpgmod:unlock\", \"unlock\": \"u\"}]").stages().getFirst();
        assertEquals("x", stage.again().orElseThrow());
        assertEquals(1, stage.effects().size());
    }

    @Test
    void aStageWaitsOnlyForItsOwnEvent() {
        Quest.Stage stage = quest("\"event\": \"rpgmod:place_entered\", \"match\": {\"place\": \"a\"}").stages().getFirst();
        assertTrue(stage.waitsFor("rpgmod:place_entered", "place", "a"));
        assertFalse(stage.waitsFor("rpgmod:place_entered", "place", "b"));
        assertFalse(stage.waitsFor("rpgmod:region_entered", "region", "a"));
        assertEquals(1, stage.count());
    }

    @Test
    void targetsAreAPlaceSomeoneOrASpotOnARoad() {
        String one = "{\"category\": \"main\", \"order\": 1, \"name\": \"n\", \"stages\": [{\"text\": \"t\", \"target\": %s, "
                + "\"event\": \"rpgmod:mob_killed\", \"match\": {\"mob\": \"a:b\"}, \"count\": 5}]}";
        assertEquals(new Quest.Target.Npc("a"), Quest.parse(json(one.formatted("{\"npc\": \"a\"}"))).stages().getFirst().target());
        assertEquals(new Quest.Target.Trail("a", 7), Quest.parse(json(one.formatted("{\"trail\": \"a\", \"at\": 7}"))).stages().getFirst().target());
        for (String broken : List.of("{}", "{\"trail\": \"a\"}", "{\"npc\": \"a\", \"at\": 1}", "null", "[]")) {
            assertThrows(RuntimeException.class, () -> Quest.parse(json(one.formatted(broken))), broken);
        }
    }

    @Test
    void brokenStagesAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> Quest.parse(json("{\"category\": \"main\", \"order\": 1, \"name\": \"n\", \"stages\": []}")));
        refused("\"event\": \"rpgmod:danced\", \"match\": {\"npc\": \"a\"}");
        refused("\"event\": \"rpgmod:place_entered\", \"match\": {\"region\": \"a\"}");
        refused("\"event\": \"rpgmod:place_entered\", \"match\": {\"place\": \"a\"}, \"count\": 2");
        refused("\"event\": \"rpgmod:mob_killed\", \"match\": {\"mob\": \"a:b\"}, \"count\": 0");
        refused("\"event\": \"rpgmod:mob_killed\", \"match\": {\"mob\": \"a:b\"}, \"cuont\": 3");
        refused("\"event\": \"rpgmod:talked_to\", \"match\": {\"npc\": \"a\"}");
        refused("\"event\": \"rpgmod:condition\", \"lines\": {\"ask\": \"a\"}");
        refused("\"event\": \"rpgmod:place_entered\", \"match\": {\"place\": \"a\"}, \"when\": {\"type\": \"rpgmod:unlocked\", \"unlock\": \"u\"}");
        refused("\"event\": \"rpgmod:delivered\", \"match\": {\"npc\": \"a\", \"material\": \"b\"}, \"lines\": {\"ask\": \"a\", \"done\": \"b\"}");
    }

    /** Decision 0037: the arrow is for getting somewhere, not for what is done there. */
    @Test
    void theSmithComesBeforeTheChief() throws IOException {
        Quest quest = Quest.parse(json(Files.readString(RESOURCES.resolve("data/rpgmod/quests/bandit_chief.json"))));
        assertTrue(quest.stages().getFirst().when().orElseThrow().toString().contains("weapon_smithed"));
        assertEquals(new Quest.Target.Npc("royal_smith"), quest.stages().getFirst().target());
    }
}
