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
import net.minecraft.resources.Identifier;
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

    private static ClassRoster roster() throws IOException {
        return ClassRoster.of(classFiles().entrySet().stream().map(f -> ClassDefinition.parse(f.getKey(), f.getValue())).toList());
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void sixClassesInScreenOrderAndOnlyTheSwordsmanIsOpen() throws IOException {
        ClassRoster roster = roster();
        assertEquals(List.of("swordsman", "spearman", "mage", "rogue", "paladin", "archer"), roster.ids());
        assertEquals(List.of("swordsman"), roster.classes().stream().filter(ClassDefinition::selectable).map(ClassDefinition::id).toList());
    }

    @Test
    void theSwordsmanKitHasAClassWeaponMarkedWithItsClass() throws IOException {
        ClassDefinition swordsman = roster().get("swordsman").orElseThrow();
        JsonObject weapon = swordsman.weapon().orElseThrow();
        assertEquals("swordsman", weapon.getAsJsonObject("components").getAsJsonObject("minecraft:custom_data")
                .getAsJsonObject("rpgmod").get("class_weapon").getAsString());
    }

    @Test
    void theScreenHasOneButtonPerClassInOrderAndEachRunsTheChooseCommand() throws IOException {
        ClassRoster roster = roster();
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
        roster().classes().forEach(c -> keys.add(c.name()));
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
    void anOpenClassNeedsAWeaponAndAReadableId() {
        assertThrows(IllegalArgumentException.class, () -> ClassDefinition.parse("knight", json("{\"order\": 2, \"selectable\": true}")));
        assertThrows(IllegalArgumentException.class, () -> ClassDefinition.parse("bad-id", json("{\"order\": 3}")));
    }

    @Test
    void twoClassesInOnePlaceAreReported() {
        TreeMap<Identifier, ClassDefinition> files = new TreeMap<>();
        for (String file : List.of("rpgmod:mage", "rpgmod:rogue", "other:mage")) {
            Identifier id = Identifier.parse(file);
            files.put(id, ClassDefinition.parse(id.getPath(), json("{\"order\": " + (id.getNamespace().equals("other") ? 2 : 1) + "}")));
        }
        List<String> problems = new ArrayList<>();
        ClassRoster.check(files, problems::add);
        assertEquals(2, problems.size(), problems.toString());
        assertTrue(problems.stream().anyMatch(p -> p.contains("same order 1")), problems.toString());
        assertTrue(problems.stream().anyMatch(p -> p.contains("same class mage")), problems.toString());
    }

    @Test
    void aClassWithoutOrderIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> ClassDefinition.parse("mage", json("{\"selectable\": false}")));
    }
}
