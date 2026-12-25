package dev.itzgamesgd.rpgmod.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonParser;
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
        assertEquals(3, request.goal().count());
        assertEquals(new Quest.Target.Place("ground"), request.goal().target());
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

    @Test
    void aFinishedOneIsOffTheBoard() {
        RequestBoard board = new RequestBoard(java.util.List.of("a", "b", "c"), "b", 3, "x", 4).finished();
        assertEquals(new RequestBoard(java.util.List.of("a", "c"), "", 0, "b", 5), board);
    }
}
