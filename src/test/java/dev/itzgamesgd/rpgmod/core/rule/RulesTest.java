package dev.itzgamesgd.rpgmod.core.rule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Decision 0047: conditions and effects are read strictly and put together freely. */
class RulesTest {
    private static final String YES = "{\"type\": \"test:yes\"}";
    private static final String NO = "{\"type\": \"test:no\"}";
    /** Given by code and not by a file: the smithy's two. */
    private static final Set<String> GIVEN_BY_CODE = Set.of("shared_moves", "weapon_smithed", "weapon_max");
    /** What waits for a story that is not written: the regions of decision 0078. */
    private static final Set<String> NOT_GIVEN_YET = Set.of("outer_regions_open");

    @BeforeAll
    static void parts() {
        Rules.condition("test:yes", fields -> player -> true);
        Rules.condition("test:no", fields -> player -> false);
    }

    private static JsonElement json(String text) {
        return JsonParser.parseString(text);
    }

    private static boolean holds(String text) {
        return Rules.condition(json(text), "when").test(null);
    }

    private static List<Effect> effects(String text) {
        return Rules.effects(json(text).getAsJsonArray().asList(), "effects");
    }

    @Test
    void conditionsAreCombined() {
        assertTrue(holds("{\"type\": \"rpgmod:all_of\", \"conditions\": [" + YES + ", " + YES + "]}"));
        assertFalse(holds("{\"type\": \"rpgmod:all_of\", \"conditions\": [" + YES + ", " + NO + "]}"));
        assertTrue(holds("{\"type\": \"rpgmod:any_of\", \"conditions\": [" + NO + ", " + YES + "]}"));
        assertFalse(holds("{\"type\": \"rpgmod:any_of\", \"conditions\": [" + NO + "]}"));
        assertTrue(holds("{\"type\": \"rpgmod:not\", \"condition\": " + NO + "}"));
    }

    @Test
    void brokenRulesAreRefusedAndSayWhere() {
        for (String broken : List.of("5", "{}", "{\"type\": \"rpgmod:nothing\"}", "{\"type\": \"rpgmod:unlocked\"}",
                "{\"type\": \"rpgmod:unlocked\", \"unlock\": \"a\", \"unlok\": \"b\"}", "{\"type\": \"rpgmod:all_of\", \"conditions\": []}",
                "{\"type\": \"rpgmod:not\", \"condition\": {\"type\": \"x\"}}")) {
            assertThrows(IllegalArgumentException.class, () -> Rules.condition(json(broken), "when"), broken);
        }
        for (String broken : List.of("[{\"type\": \"rpgmod:give_money\"}]", "[{\"type\": \"rpgmod:give_money\", \"amount\": 0}]",
                "[{\"type\": \"rpgmod:give_money\", \"amount\": 2.5}]", "[{\"type\": \"rpgmod:give_money\", \"amount\": {\"min\": 3, \"max\": 2}}]",
                "[{\"type\": \"rpgmod:give_money\", \"amount\": 5, \"chance\": 0}]", "[{\"type\": \"rpgmod:give_money\", \"amount\": 5, \"chance\": 1.5}]")) {
            assertThrows(IllegalArgumentException.class, () -> effects(broken), broken);
        }
        String where = assertThrows(IllegalArgumentException.class, () -> effects("[{\"type\": \"rpgmod:unlock\", \"unlock\": \"a\"}, {\"type\": \"rpgmod:unlock\"}]")).getMessage();
        assertTrue(where.contains("effects[1]"), where);
    }

    @Test
    void anAmountIsOneNumberOrEveryNumberBetween() {
        assertEquals(new Amount(5, 5), Amount.parse(json("5"), "amount"));
        Amount amount = Amount.parse(json("{\"min\": 6, \"max\": 10}"), "amount");
        RandomSource random = RandomSource.create(1);
        Set<Integer> seen = new TreeSet<>();
        for (int i = 0; i < 1000; i++) seen.add(amount.roll(random));
        assertEquals(Set.of(6, 7, 8, 9, 10), seen);
    }

    @Test
    void whatAConditionAsksForIsGivenSomewhere() throws IOException {
        Set<String> asked = new TreeSet<>();
        Set<String> given = new TreeSet<>(GIVEN_BY_CODE);
        List<String> messages = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/resources/data/rpgmod"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".json")).toList()) collect(json(Files.readString(file)), asked, given, messages);
        }
        assertFalse(asked.isEmpty());
        for (String later : NOT_GIVEN_YET) {
            assertFalse(given.contains(later), later + " is given now, so it no longer belongs in this list");
            assertTrue(asked.remove(later), later + " is not asked for any more");
        }
        assertTrue(given.containsAll(asked), asked + " are asked for, only " + given + " are given");
        for (String lang : List.of("ko_kr", "en_us")) {
            String words = Files.readString(Path.of("src/main/resources/assets/rpgmod/lang/" + lang + ".json"));
            for (String message : messages) assertTrue(words.contains("\"" + message + "\""), message + " in " + lang);
        }
    }

    private static void collect(JsonElement element, Set<String> asked, Set<String> given, List<String> messages) {
        if (element.isJsonArray()) element.getAsJsonArray().forEach(e -> collect(e, asked, given, messages));
        if (!element.isJsonObject()) return;
        var object = element.getAsJsonObject();
        String type = object.has("type") && object.get("type").isJsonPrimitive() ? object.get("type").getAsString() : "";
        if (type.equals("rpgmod:unlocked")) asked.add(object.get("unlock").getAsString());
        if (type.equals("rpgmod:unlock")) {
            given.add(object.get("unlock").getAsString());
            if (object.has("message")) messages.add(object.get("message").getAsString());
        }
        object.entrySet().forEach(e -> collect(e.getValue(), asked, given, messages));
    }
}
