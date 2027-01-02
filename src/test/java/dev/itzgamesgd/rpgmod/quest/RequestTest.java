package dev.itzgamesgd.rpgmod.quest;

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
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Decision 0054: how a request's file is read. */
class RequestTest {
    private static final String GOOD = """
            {"name": "n", "goal": {"text": "t", "target": "ground", "event": "rpgmod:mob_killed", "match": {"mob": "a:b"}, "count": 3},
             "rewards": [{"type": "rpgmod:give_money", "amount": 5}]}""";

    private static Request parse(String json) {
        return Request.parse(JsonParser.parseString(json));
    }

    @Test
    void aGoalIsLikeAStage() {
        Request request = parse(GOOD);
        assertEquals(3, request.at(0).count());
        assertEquals(new Quest.Target.Place("ground"), request.at(0).target());
        assertEquals(1, request.rewards().size());
    }

    @Test
    void whatMakesNoSenseIsRefused() {
        for (String[] change : new String[][] {{"\"name\": \"n\", ", ""}, {"[{\"type\": \"rpgmod:give_money\", \"amount\": 5}]", "[]"}, {"\"name\"", "\"extra\": 1, \"name\""},
                {"\"count\": 3", "\"count\": 0"}, {"\"count\": 3", "\"count\": 3, \"again\": \"x\""},
                {"\"event\": \"rpgmod:mob_killed\", \"match\": {\"mob\": \"a:b\"}, \"count\": 3", "\"event\": \"rpgmod:talked_to\", \"match\": {\"npc\": \"a\"}, \"lines\": {\"done\": \"x\"}"}}) {
            assertThrows(IllegalArgumentException.class, () -> parse(GOOD.replace(change[0], change[1])), change[0] + " to " + change[1]);
        }
    }

    /** Decision 0085. */
    @Test
    void aFavorGoesFromOneStageToTheNextAndEndsWithWhoeverPays() {
        String talk = "{\"text\": \"a.%s\", \"target\": {\"npc\": \"x\"}, \"event\": \"rpgmod:talked_to\", \"match\": {\"npc\": \"x\"}, \"lines\": {\"done\": \"d\"}}";
        String asks = "{\"text\": \"a.first\", \"target\": {\"npc\": \"x\"}, \"event\": \"rpgmod:agreed\", \"match\": {\"npc\": \"x\"}, \"lines\": {\"ask\": \"a\", \"offer\": \"o\", \"done\": \"d\"}}";
        String kill = "{\"text\": \"a.kill\", \"target\": \"p\", \"event\": \"rpgmod:mob_killed\", \"match\": {\"mob\": \"a:b\"}, \"count\": 2}";
        String favor = "{\"name\": \"n\", \"asks\": \"who\", \"stages\": [%s], \"rewards\": [{\"type\": \"rpgmod:give_money\", \"amount\": 5}]}";
        Request request = parse(favor.formatted(asks + "," + kill + "," + talk.formatted("last")));
        assertTrue(request.favor() && request.askedBy("x") && !request.askedBy("y"));
        assertEquals("kill", request.at(1).name());
        assertEquals("last", request.at(9).name());
        for (String broken : new String[] {asks + "," + kill, "", asks + "," + talk.formatted("last").replace("\"lines\"", "\"scene\": \"s\", \"lines\""), talk.formatted("last"),
                asks + "," + asks + "," + talk.formatted("last")}) {
            assertThrows(IllegalArgumentException.class, () -> parse(favor.formatted(broken)), broken);
        }
        assertThrows(IllegalArgumentException.class, () -> parse(GOOD.replace("\"name\"", "\"asks\": \"who\", \"name\"")), "a favor has stages");
    }

    /** What is said to them would be heard twice, or not at all. */
    @Test
    void nobodyOfAFavorIsAwaitedByTheMainPath() throws IOException {
        Set<String> main = new HashSet<>();
        for (JsonObject quest : files("quests")) for (JsonElement stage : quest.getAsJsonArray("stages")) npc(stage).ifPresent(main::add);
        for (JsonObject request : files("requests")) {
            if (request.has("stages")) for (JsonElement stage : request.getAsJsonArray("stages")) npc(stage).ifPresent(npc -> assertFalse(main.contains(npc), npc));
        }
    }

    private static Optional<String> npc(JsonElement stage) {
        JsonObject match = stage.getAsJsonObject().getAsJsonObject("match");
        return match == null || !match.has("npc") ? Optional.empty() : Optional.of(match.get("npc").getAsString());
    }

    private static List<JsonObject> files(String folder) throws IOException {
        try (Stream<Path> files = Files.list(Path.of("src/main/resources/data/rpgmod", folder))) {
            List<JsonObject> read = new ArrayList<>();
            for (Path file : files.toList()) read.add(JsonParser.parseString(Files.readString(file)).getAsJsonObject());
            return read;
        }
    }

    @Test
    void aFinishedOneIsOffTheBoard() {
        RequestBoard board = new RequestBoard(List.of("a", "b", "c"), "b", 1, 3, "x", 4, Set.of("z"));
        assertEquals(new RequestBoard(List.of("a", "c"), "", 0, 0, "b", 5, Set.of("z")), board.finished(false));
        assertEquals(new RequestBoard(List.of("a", "c"), "", 0, 0, "b", 5, Set.of("b", "z")), board.finished(true));
    }

    @Test
    void aFavorWaitsWhileAMainQuestIsActive() {
        RequestBoard board = new RequestBoard(List.of(), "", 0, 0, "", 0, Set.of());
        assertTrue(Requests.waits(false, true, "withered_flowers", board, true));
        assertFalse(Requests.waits(true, true, "withered_flowers", board, true));
        assertFalse(Requests.waits(false, false, "withered_flowers", board, true));
        assertFalse(Requests.waits(false, true, "withered_flowers", board, false));
    }
}
