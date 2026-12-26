package dev.itzgamesgd.rpgmod.zone.barrier;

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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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
    void theFirstBarrierClosesRealRegions() throws IOException {
        Barrier barrier = Barrier.parse(file());
        String preset = Files.readString(RESOURCES.resolve("data/rpgmod/worldgen/world_preset/rpg.json"));
        for (String region : barrier.regions()) assertTrue(preset.contains("\"" + region + "\""), region);
        // Where the game is now must stay open.
        assertFalse(barrier.regions().contains("forest"));
        assertFalse(barrier.regions().contains("plains"));
        for (String lang : List.of("ko_kr", "en_us")) {
            String words = Files.readString(RESOURCES.resolve("assets/rpgmod/lang/" + lang + ".json"));
            assertTrue(words.contains("\"" + barrier.message() + "\""), barrier.message() + " in " + lang);
        }
    }

    /** Nothing the game sends people to may lie behind the wall (decision 0078). Whoever puts a story there opens the region first. */
    @Test
    void nothingToDoLiesInAClosedRegion() throws IOException {
        List<String> closed = Barrier.parse(file()).regions();
        Path data = RESOURCES.resolve("data/rpgmod");
        Set<String> places = new HashSet<>();
        JsonParser.parseString(Files.readString(data.resolve("worldgen/world_preset/rpg.json"))).getAsJsonObject().getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                .getAsJsonObject("generator").getAsJsonObject("biome_source").getAsJsonObject("layout").getAsJsonArray("places").forEach(place -> {
                    if (closed.contains(place.getAsJsonObject().get("region").getAsString())) places.add(place.getAsJsonObject().get("id").getAsString());
                });
        assertFalse(places.isEmpty());
        try (Stream<Path> files = Files.walk(data)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".json") && !data.relativize(f).startsWith("worldgen")).toList()) {
                Set<String> named = new HashSet<>();
                words(JsonParser.parseString(Files.readString(file)), named);
                named.retainAll(places);
                assertEquals(Set.of(), named, file.toString());
            }
        }
    }

    private static void words(JsonElement json, Set<String> all) {
        if (json.isJsonObject()) json.getAsJsonObject().asMap().values().forEach(value -> words(value, all));
        else if (json.isJsonArray()) json.getAsJsonArray().forEach(value -> words(value, all));
        else if (json.isJsonPrimitive()) all.add(json.getAsString());
    }

    @Test
    void brokenFilesAreRefused() {
        for (String field : List.of("regions", "open_when", "message")) {
            JsonObject json = file();
            json.remove(field);
            assertThrows(IllegalArgumentException.class, () -> Barrier.parse(json), field);
        }
        JsonObject json = file();
        json.add("regions", JsonParser.parseString("[]"));
        assertThrows(IllegalArgumentException.class, () -> Barrier.parse(json));
        JsonObject bad = file();
        bad.addProperty("open_when", "outer_regions_open");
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
