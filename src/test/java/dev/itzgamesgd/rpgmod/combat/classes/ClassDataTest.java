package dev.itzgamesgd.rpgmod.combat.classes;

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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Decision 0017: the shipped classes, the selection screen and the translations agree with each other. */
class ClassDataTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path DATA = RESOURCES.resolve("data/rpgmod");

    private static Map<String, JsonElement> classFiles() throws IOException {
        Map<String, JsonElement> found = new TreeMap<>();
        try (Stream<Path> files = Files.list(DATA.resolve("classes"))) {
            for (Path p : files.toList()) {
                found.put(p.getFileName().toString().replace(".json", ""), JsonParser.parseString(Files.readString(p)));
            }
        }
        return found;
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void sixClassesInScreenOrderAndOnlyTheSwordsmanIsOpen() throws IOException {
        ClassRoster roster = ClassRoster.of(classFiles());
        assertEquals(List.of(), roster.problems());
        assertEquals(List.of("swordsman", "spearman", "mage", "rogue", "paladin", "archer"), roster.ids());
        assertEquals(List.of("swordsman"), roster.classes().stream().filter(ClassDefinition::selectable).map(ClassDefinition::id).toList());
    }

    @Test
    void theSwordsmanKitHasAClassWeaponMarkedWithItsClass() throws IOException {
        ClassDefinition swordsman = ClassRoster.of(classFiles()).get("swordsman").orElseThrow();
        JsonObject weapon = swordsman.weapon().orElseThrow();
        assertEquals("swordsman", weapon.getAsJsonObject("components").getAsJsonObject("minecraft:custom_data")
                .getAsJsonObject("rpgmod").get("class_weapon").getAsString());
    }

    @Test
    void theScreenHasOneButtonPerClassInOrderAndEachRunsTheChooseCommand() throws IOException {
        ClassRoster roster = ClassRoster.of(classFiles());
        JsonObject dialog = json(Files.readString(DATA.resolve("dialog/class_select.json")));
        assertFalse(dialog.get("can_close_with_escape").getAsBoolean(), "the screen must not close with Escape");
        List<String> commands = new ArrayList<>();
        for (JsonElement action : dialog.getAsJsonArray("actions")) {
            JsonObject run = action.getAsJsonObject().getAsJsonObject("action");
            assertEquals("run_command", run.get("type").getAsString());
            commands.add(run.get("command").getAsString());
        }
        assertEquals(roster.ids().stream().map(id -> "rpgmod class choose " + id).toList(), commands);
    }

    @Test
    void everyTranslationKeyExistsInKoreanAndEnglish() throws IOException {
        JsonObject ko = json(Files.readString(RESOURCES.resolve("assets/rpgmod/lang/ko_kr.json")));
        JsonObject en = json(Files.readString(RESOURCES.resolve("assets/rpgmod/lang/en_us.json")));
        List<String> keys = new ArrayList<>();
        ClassRoster.of(classFiles()).classes().forEach(c -> keys.add(c.name()));
        String dialog = Files.readString(DATA.resolve("dialog/class_select.json"));
        var m = java.util.regex.Pattern.compile("\"translate\": \"([^\"]+)\"").matcher(dialog);
        while (m.find()) keys.add(m.group(1));
        String code = Files.readString(Path.of("src/main/java/dev/itzgamesgd/rpgmod/combat/classes/ClassCommands.java"));
        var c = java.util.regex.Pattern.compile("\"(message\\.rpgmod\\.class\\.[a-z_]+)\"").matcher(code);
        while (c.find()) keys.add(c.group(1));
        keys.add("item.rpgmod.swordsman_sword");
        for (String key : keys) {
            assertTrue(ko.has(key), "ko_kr is missing " + key);
            assertTrue(en.has(key), "en_us is missing " + key);
        }
    }

    @Test
    void brokenFilesAreReportedAndTheRestStillLoads() {
        Map<String, JsonElement> files = new TreeMap<>();
        files.put("swordsman", json("{\"order\": 1, \"selectable\": true, \"kit\": {\"weapon\": {\"id\": \"minecraft:iron_sword\"}}}"));
        files.put("knight", json("{\"order\": 2, \"selectable\": true}"));
        files.put("Bad-Id", json("{\"order\": 3}"));
        files.put("twin", json("{\"order\": 1}"));
        ClassRoster roster = ClassRoster.of(files);
        assertEquals(List.of("swordsman", "twin"), roster.ids());
        assertEquals(3, roster.problems().size(), roster.problems().toString());
        assertTrue(roster.problems().stream().anyMatch(p -> p.contains("knight") && p.contains("no weapon")));
    }

    @Test
    void aClassWithoutOrderIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> ClassDefinition.parse("mage", json("{\"selectable\": false}")));
    }
}
