package dev.itzgamesgd.rpgmod.zone.dungeon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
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

    /** Decision 0095: a road that no layout has would lead nobody anywhere. */
    @Test
    void theRoadsThatLeadToThemAreThere() throws IOException {
        Path data = Path.of("src/main/resources/data/rpgmod");
        String layout = Files.readString(data.resolve("worldgen/world_preset/rpg.json"));
        try (var files = Files.list(data.resolve("dungeons"))) {
            List<String> roads = files.map(DungeonTest::read).filter(json -> json.has("road")).map(json -> json.get("road").getAsString()).toList();
            assertTrue(roads.contains("temple_road"));
        assertEquals("temple_road", parse(GOOD.replace("\"start\"", "\"road\": \"temple_road\", \"start\"")).road().orElseThrow());
            for (String road : roads) assertTrue(layout.contains("\"id\": \"" + road + "\""), road);
        }
    }

    private static JsonObject read(Path file) {
        try {
            return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String with(String device) {
        return GOOD.replace("\"door\": [0, -9]}", "\"door\": [0, -9], \"device\": " + device + "}");
    }

    /** Decision 0094. */
    @Test
    void aRoomMayHaveToBeSolved() {
        String stones = "{\"type\": \"stones\", \"at\": [[-3, -3], [3, -3], [0, 4]], \"damage\": 6}";
        String spikes = "{\"type\": \"spikes\", \"end\": [0, -6], \"damage\": 8, \"warned\": 20, \"every\": 30, \"beats\": [[[-5, 2, 5, 4]], [[-5, -1, 0, 1], [2, -1, 5, 1]]]}";
        assertTrue(parse(GOOD).rooms().getFirst().quiet());
        for (String device : new String[] {stones, spikes}) {
            Dungeon dungeon = parse(with(device));
            assertTrue(!dungeon.rooms().getFirst().quiet() && dungeon.rooms().getLast().device().isEmpty());
        }
        assertEquals(3, parse(with(stones)).rooms().getFirst().device().orElseThrow().stands().size());
        for (String bad : new String[] {
                stones.replace("stones", "levers"), stones.replace("[3, -3]", "[-3, -3]"), stones.replace("[0, 4]", "[0, 7]"), stones.replace("6}", "6, \"extra\": 1}"),
                spikes.replace("[0, -6]", "[0, 3]"), spikes.replace("5, 4]", "8, 4]"), spikes.replace("[-5, 2, 5, 4]", "[5, 2, -5, 4]"), spikes.replace("20", "5")}) {
            assertThrows(IllegalArgumentException.class, () -> parse(with(bad)), bad);
        }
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
