package dev.itzgamesgd.rpgmod.core.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** Decision 0018, core 2: a broken file is left out and reported, and the others still load. */
class DataFolderTest {
    private static final Identifier ONE = Identifier.parse("rpgmod:one");
    private static final Identifier TWO = Identifier.parse("rpgmod:deep/two");
    private static final Identifier BAD = Identifier.parse("rpgmod:bad");

    private static DataFolder<Integer> numbers() {
        return new DataFolder<>("numbers", (id, json) -> json.getAsJsonObject().get("n").getAsInt(),
                (all, problem) -> all.forEach((id, n) -> {
                    if (n < 0) problem.accept(id + " is negative");
                }));
    }

    @Test
    void aBrokenFileIsReportedAndTheRestLoads() {
        DataFolder<Integer> folder = numbers();
        folder.load(Map.of(ONE, JsonParser.parseString("{\"n\": 1}"), TWO, JsonParser.parseString("{\"n\": -2}"),
                BAD, JsonParser.parseString("[]")), List.of("numbers/rpgmod:torn: not JSON"));
        folder.runCheck();
        assertEquals(Map.of(ONE, 1, TWO, -2), folder.all());
        assertEquals(Optional.of(1), folder.get(ONE));
        assertEquals(Optional.empty(), folder.get(BAD));
        assertEquals(3, folder.problems().size(), folder.problems().toString());
        assertTrue(folder.problems().stream().anyMatch(p -> p.contains("rpgmod:bad")), folder.problems().toString());
        assertTrue(folder.problems().contains("numbers: rpgmod:deep/two is negative"), folder.problems().toString());
    }

    @Test
    void loadingAgainReplacesEntriesAndProblems() {
        DataFolder<Integer> folder = numbers();
        folder.load(Map.of(ONE, JsonParser.parseString("{\"n\": 1}")), List.of("numbers/rpgmod:torn: not JSON"));
        folder.runCheck();
        folder.load(Map.of(TWO, JsonParser.parseString("{\"n\": 2}")), List.of());
        folder.runCheck();
        assertEquals(Set.of(TWO), folder.all().keySet());
        assertEquals(List.of(), folder.problems());
    }

    @Test
    void aFolderNameCanBeRegisteredOnce() {
        DataFolders.register("test_only_folder", (id, json) -> json, (all, problem) -> { });
        assertThrows(IllegalStateException.class,
                () -> DataFolders.register("test_only_folder", (id, json) -> json, (all, problem) -> { }));
    }
}
