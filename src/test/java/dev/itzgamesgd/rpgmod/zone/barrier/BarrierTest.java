package dev.itzgamesgd.rpgmod.zone.barrier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Decision 0039: where a barrier's wall stands, who it keeps out and where someone past it goes. */
class BarrierTest {
    private static final Path RESOURCES = Path.of("src/main/resources");

    private static JsonObject file() {
        try {
            return JsonParser.parseString(Files.readString(RESOURCES.resolve("data/rpgmod/barriers/forest.json"))).getAsJsonObject();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void theFirstBarrierClosesRealRegionsAndOpensWithTheChief() throws IOException {
        Barrier barrier = Barrier.parse(file());
        String preset = Files.readString(RESOURCES.resolve("data/rpgmod/worldgen/world_preset/rpg.json"));
        for (String region : barrier.regions()) assertTrue(preset.contains("\"" + region + "\""), region);
        // Where the game is now must stay open.
        assertFalse(barrier.regions().contains("forest"));
        assertFalse(barrier.regions().contains("plains"));
        assertEquals("rpgmod:bandit_chief", barrier.opensOnKill().orElseThrow().toString());
        for (String lang : List.of("ko_kr", "en_us")) {
            String words = Files.readString(RESOURCES.resolve("assets/rpgmod/lang/" + lang + ".json"));
            for (String key : List.of(barrier.message(), "message.rpgmod.barrier.opened")) assertTrue(words.contains("\"" + key + "\""), key + " in " + lang);
        }
    }

    @Test
    void brokenFilesAreRefused() {
        for (String field : List.of("regions", "unlock", "message")) {
            JsonObject json = file();
            json.remove(field);
            assertThrows(IllegalArgumentException.class, () -> Barrier.parse(json), field);
        }
        JsonObject json = file();
        json.add("regions", JsonParser.parseString("[]"));
        assertThrows(IllegalArgumentException.class, () -> Barrier.parse(json));
        JsonObject bad = file();
        bad.addProperty("opens_on_kill", "Not An Id");
        assertThrows(IllegalArgumentException.class, () -> Barrier.parse(bad));
    }

    @Test
    void theWallIsTheClosedColumnsBesideOpenOnesAndFacesThem() {
        // Closed to the west of x = 10.
        List<BarrierGeometry.Wall> wall = BarrierGeometry.wall((x, z) -> x < 10, 10, 0, 3);
        assertEquals(7, wall.size(), wall.toString());
        assertTrue(wall.stream().allMatch(w -> w.x() == 9 && w.faces() == BarrierGeometry.EAST), wall.toString());
        // A corner faces two ways.
        List<BarrierGeometry.Wall> corner = BarrierGeometry.wall((x, z) -> x >= 0 && z >= 0, 0, 0, 2);
        assertEquals(5, corner.size(), corner.toString());
        BarrierGeometry.Wall tip = corner.stream().filter(w -> w.x() == 0 && w.z() == 0).findFirst().orElseThrow();
        assertEquals(BarrierGeometry.NORTH | BarrierGeometry.WEST, tip.faces());
        assertEquals(Set.of(), BarrierGeometry.wall((x, z) -> false, 0, 0, 5).stream().collect(Collectors.toSet()));
        assertEquals(List.of(), BarrierGeometry.wall((x, z) -> true, 0, 0, 5));
    }

    @Test
    void someonePastItIsPutOnOpenGroundTowardsTheMiddle() {
        // Closed beyond 100 blocks west of the middle.
        int[] spot = BarrierGeometry.retreat((x, z) -> x < -100, -300.5, 0.5, 6).orElseThrow();
        assertTrue(spot[0] >= -94 && spot[0] <= -92, "x " + spot[0]);
        assertTrue(BarrierGeometry.retreat((x, z) -> true, -300, 0, 6).isEmpty());
    }
}
