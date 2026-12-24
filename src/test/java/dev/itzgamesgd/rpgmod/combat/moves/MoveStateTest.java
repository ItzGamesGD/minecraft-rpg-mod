package dev.itzgamesgd.rpgmod.combat.moves;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.combat.moves.MoveState.Outcome;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Decision 0034: the timing of dodge, parry and counter, tick by tick. */
class MoveStateTest {
    private static final MoveRules RULES = new MoveRules(new MoveRules.Dodge(3, 8, 16), new MoveRules.Counter(30, 2, 20), new MoveRules.Parry(5, 16, 50, 1.5));

    private static JsonObject file() throws IOException {
        return JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/rpgmod/moves/shared.json"))).getAsJsonObject();
    }

    @Test
    void aDodgeCoversItsTicksAndThenCools() {
        for (int late = 0; late < 12; late++) {
            MoveState state = new MoveState();
            assertTrue(state.dodge(RULES, 100));
            assertEquals(late < 8 ? Outcome.DODGED : Outcome.HIT, state.blow(RULES, 100 + late, true), "blow " + late + " ticks after the press");
        }
        MoveState state = new MoveState();
        state.dodge(RULES, 100);
        assertFalse(state.dodge(RULES, 115));
        assertTrue(state.dodge(RULES, 116));
    }

    @Test
    void aDodgedBlowOpensOneCounter() {
        MoveState state = new MoveState();
        state.dodge(RULES, 100);
        assertFalse(state.counterOpen(103), "a dodge without a blow opens nothing");
        state.blow(RULES, 103, true);
        assertTrue(state.counterOpen(103) && state.counterOpen(132));
        assertFalse(state.counterOpen(133));
        state.counterUsed();
        assertFalse(state.counterOpen(104));
    }

    @Test
    void aParryHasToBeOnTimeAndAMissIsWaitedOut() {
        for (int late = 0; late < 8; late++) {
            MoveState state = new MoveState();
            assertTrue(state.parry(RULES, 100));
            assertEquals(late < 5 ? Outcome.PARRIED : Outcome.HIT, state.blow(RULES, 100 + late, true), "blow " + late + " ticks after the press");
        }
        MoveState missed = new MoveState();
        missed.parry(RULES, 100);
        assertFalse(missed.parry(RULES, 120));
        assertTrue(missed.parry(RULES, 121));
        MoveState hit = new MoveState();
        hit.parry(RULES, 100);
        hit.blow(RULES, 102, true);
        assertEquals(Outcome.HIT, hit.blow(RULES, 102, true), "one guard is for one blow");
        assertTrue(hit.parry(RULES, 103), "a parry that worked does not cool down");
    }

    @Test
    void someBlowsCannotBeParriedAndADodgeLowersTheGuard() {
        MoveState state = new MoveState();
        state.parry(RULES, 100);
        assertEquals(Outcome.HIT, state.blow(RULES, 101, false));
        MoveState both = new MoveState();
        both.parry(RULES, 100);
        both.dodge(RULES, 101);
        assertEquals(Outcome.DODGED, both.blow(RULES, 102, true));
        assertFalse(both.parry(RULES, 103), "no guard during a dodge");
    }

    @Test
    void theFileIsWhatCountsWithoutIt() throws IOException {
        assertEquals(MoveRules.FALLBACK, MoveRules.parse(file()));
    }

    @Test
    void brokenNumbersAreNamed() throws IOException {
        for (String[] broken : new String[][] {{"dodge", "distance", "90"}, {"dodge", "cooldown_ticks", "0"}, {"counter", "damage", "0.5"}, {"parry", "window_ticks", "2.5"}}) {
            JsonObject json = file();
            json.getAsJsonObject(broken[0]).add(broken[1], JsonParser.parseString(broken[2]));
            String message = assertThrows(IllegalArgumentException.class, () -> MoveRules.parse(json)).getMessage();
            assertTrue(message.contains(broken[0] + "." + broken[1]), message);
        }
        JsonObject json = file();
        json.getAsJsonObject("parry").remove("window_ticks");
        assertThrows(IllegalArgumentException.class, () -> MoveRules.parse(json));
    }
}
