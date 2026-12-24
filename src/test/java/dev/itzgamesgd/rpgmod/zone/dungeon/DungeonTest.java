package dev.itzgamesgd.rpgmod.zone.dungeon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/** Decision 0055: how a dungeon's file is read. */
class DungeonTest {
    private static final String GOOD = """
            {"name": "n", "level": 4, "place": "p", "offset": [1, 2], "yaw": 90, "start": [0, 2], "leave": [0, 6],
             "rooms": [{"template": "a", "at": [0, 0], "reach": 7, "door": [0, -9]},
                       {"template": "b", "at": [0, -24], "reach": 10, "waves": [[{"mob": "a:b", "at": [1, 9]}], [{"mob": "a:b", "at": [0, 0]}]]}],
             "rewards": [{"type": "rpgmod:give_money", "amount": 5}]}""";

    private static Dungeon parse(String json) {
        return Dungeon.parse(JsonParser.parseString(json));
    }

    @Test
    void roomsFollowEachOther() {
        Dungeon dungeon = parse(GOOD);
        assertEquals(2, dungeon.rooms().size());
        assertEquals(1, dungeon.fights());
        assertEquals("rpgmod:room/a", dungeon.rooms().getFirst().template().toString());
        assertTrue(dungeon.rooms().getLast().door().isEmpty());
    }

    @Test
    void whatCannotBePlayedIsRefused() {
        for (String[] change : new String[][] {
                {", \"door\": [0, -9]", ""}, // no way on
                {"\"reach\": 10,", "\"reach\": 10, \"door\": [0, -12],"}, // a way to nowhere
                {"\"at\": [1, 9]", "\"at\": [1, 10]"}, // in the wall
                {"\"start\": [0, 2]", "\"start\": [0, 8]"},
                {", \"waves\": [[{\"mob\": \"a:b\", \"at\": [1, 9]}], [{\"mob\": \"a:b\", \"at\": [0, 0]}]]", ""}, // nothing to win
                {"[{\"mob\": \"a:b\", \"at\": [0, 0]}]", "[]"},
                {"\"level\": 4", "\"level\": 4, \"extra\": 1"}}) {
            assertTrue(GOOD.contains(change[0]), change[0]);
            assertThrows(IllegalArgumentException.class, () -> parse(GOOD.replace(change[0], change[1])), change[0] + " to " + change[1]);
        }
    }
}
