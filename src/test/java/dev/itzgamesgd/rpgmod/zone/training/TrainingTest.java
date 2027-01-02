package dev.itzgamesgd.rpgmod.zone.training;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Decision 0063: how an exercise is read, and what is remembered of it. */
class TrainingTest {
    private static final String HOLD = """
            {"name": "n", "order": 1, "npc": "k", "room": "r", "reach": 11, "start": [0, 5], "leave": [0, 9],
             "hold": {"seconds": 90, "from": [[-8, 0]], "stages": [{"after": 0, "at_once": 3, "mobs": ["a:b"]}, {"after": 10, "at_once": 4, "mobs": ["a:c"]}]},
             "marks": [{"at": 10, "rewards": [{"type": "rpgmod:give_money", "amount": 5}]}, {"at": 20, "rewards": [{"type": "rpgmod:give_money", "amount": 5}]}]}""";
    private static final String TRIAL = """
            {"name": "n", "order": 1, "npc": "k", "room": "r", "reach": 11, "start": [0, 5], "leave": [0, 9],
             "trial": {"mob": "a:b", "at": [0, -3], "answers": 10, "hits": 3}, "marks": [{"at": 10, "rewards": [{"type": "rpgmod:give_money", "amount": 5}]}]}""";

    private static Training parse(String json) {
        return Training.parse(JsonParser.parseString(json));
    }

    @Test
    void aStageComesOnceSoManyAreDown() {
        Training.Hold hold = parse(HOLD).hold().orElseThrow();
        assertEquals(3, hold.stage(0).atOnce());
        assertEquals(3, hold.stage(9).atOnce());
        assertEquals(4, hold.stage(10).atOnce());
        assertEquals(4, hold.stage(99).atOnce());
        assertEquals(10, parse(TRIAL).trial().orElseThrow().answers());
    }

    @Test
    void whatCannotBePlayedIsRefused() {
        for (String[] change : new String[][] {
                {HOLD, "\"after\": 0", "\"after\": 1"}, // nobody to begin with
                {HOLD, "\"after\": 10", "\"after\": 0"},
                {HOLD, "\"at\": 20", "\"at\": 10"},
                {HOLD, "[[-8, 0]]", "[[-11, 0]]"}, // in the wall
                {HOLD, "[[-8, 0]]", "[]"},
                {TRIAL, "\"at\": 10", "\"at\": 11"}, // never reached
                {TRIAL, "\"order\": 1", "\"order\": 1, \"extra\": 1"},
                {TRIAL, "\"trial\": {\"mob\": \"a:b\", \"at\": [0, -3], \"answers\": 10, \"hits\": 3},", ""}}) {
            assertTrue(change[0].contains(change[1]), change[1]);
            assertThrows(IllegalArgumentException.class, () -> parse(change[0].replace(change[1], change[2])), change[1] + " to " + change[2]);
        }
    }

    /** Decision 0111: a lesson counts only the answer it teaches, and opens its key as it begins. */
    @Test
    void aLessonCountsOnlyWhatItTeaches() {
        Training.Trial any = parse(TRIAL).trial().orElseThrow();
        assertTrue(any.counts(true) && any.counts(false));
        String lesson = TRIAL.replace("\"hits\": 3}", "\"hits\": 3, \"answer\": \"parry\"}, \"teaches\": [{\"type\": \"rpgmod:unlock\", \"unlock\": \"u\"}]");
        Training parry = parse(lesson);
        assertTrue(parry.trial().orElseThrow().counts(true));
        assertFalse(parry.trial().orElseThrow().counts(false));
        assertEquals(1, parry.teaches().size());
        assertEquals(0, parse(TRIAL).teaches().size());
        assertThrows(IllegalArgumentException.class, () -> parse(lesson.replace("\"parry\"", "\"block\"")));
    }

    @Test
    void onlyABetterResultIsRemembered() {
        TrainingRecord record = TrainingRecord.SECTION.empty();
        assertEquals(0, record.best("a"));
        assertEquals(7, record.reached("a", 7).reached("a", 3).best("a"));
        assertEquals(Optional.empty(), record.back());
    }
}
