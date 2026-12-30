package dev.itzgamesgd.rpgmod.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.core.interact.Saying;
import dev.itzgamesgd.rpgmod.PlaceBlocks;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Decision 0061: the people without a name have room where they stand and walk, and what they say and wear exists. */
class TownsfolkFilesTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path DATA = RESOURCES.resolve("data/rpgmod");
    /** What one can stand in. */
    private static final Pattern SOFT = Pattern.compile("minecraft:(air|short_grass|fern|bush|firefly_bush|leaf_litter|wildflowers|pink_petals|dandelion|poppy|cornflower"
            + "|oxeye_daisy|allium|azure_bluet|.*_tulip|.*_carpet|.*_sapling|brown_mushroom|red_mushroom)");
    /** Three lines over a head at the very most, two nearly always. */
    private static final int WORDS = 3 * 200 - 190;

    private static JsonElement read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file));
    }

    private static Map<String, JsonObject> towns() throws IOException {
        Map<String, JsonObject> found = new TreeMap<>();
        try (Stream<Path> files = Files.list(DATA.resolve("townsfolk"))) {
            for (Path file : files.toList()) found.put(file.getFileName().toString().replace(".json", ""), read(file).getAsJsonObject());
        }
        return found;
    }

    /** Conditions belong to features that are not running here. The game tests read the files whole. */
    static JsonElement withoutConditions(JsonElement element) {
        if (element.isJsonArray()) element.getAsJsonArray().forEach(TownsfolkFilesTest::withoutConditions);
        if (element.isJsonObject()) {
            element.getAsJsonObject().remove("when");
            element.getAsJsonObject().remove("greets");
            element.getAsJsonObject().remove("joins");
            element.getAsJsonObject().remove("calls");
            element.getAsJsonObject().entrySet().forEach(e -> withoutConditions(e.getValue()));
        }
        return element;
    }

    /** Every line someone says in passing, with a name or without: its key and its condition's type. */
    private static Map<String, String> lines() throws IOException {
        Map<String, String> lines = new TreeMap<>();
        for (JsonObject town : towns().values()) {
            town.getAsJsonObject("people").entrySet().forEach(person -> collect(person.getValue().getAsJsonObject(), lines));
        }
        try (Stream<Path> npcs = Files.list(DATA.resolve("npcs"))) {
            for (Path npc : npcs.toList()) collect(read(npc).getAsJsonObject(), lines);
        }
        for (Scene scene : SceneFilesTest.scenes().values()) {
            Stream.of(scene.first(), scene.moving(), scene.waiting(), scene.danger(), scene.there()).flatMap(List::stream).forEach(line -> lines.put(line, ""));
            // Answers and names are written elsewhere.
            scene.talks().stream().flatMap(talk -> talk.says().stream()).flatMap(Saying::keys).filter(key -> key.startsWith("say.")).forEach(line -> lines.put(line, ""));
        }
        try (Stream<Path> companions = Files.list(DATA.resolve("companions"))) {
            for (Path companion : companions.toList()) Companion.parse(withoutConditions(read(companion))).reacts().values().forEach(says -> says.forEach(line -> lines.put(line.text(), "")));
        }
        try (Stream<Path> defences = Files.list(DATA.resolve("defences"))) {
            for (Path defence : defences.toList()) {
                read(defence).getAsJsonObject().getAsJsonObject("people").entrySet().forEach(person -> collect(person.getValue().getAsJsonObject(), lines));
            }
        }
        try (Stream<Path> sights = Files.list(DATA.resolve("sights"))) {
            for (Path sight : sights.toList()) {
                for (String kind : List.of("people", "carts")) {
                    if (read(sight).getAsJsonObject().has(kind)) read(sight).getAsJsonObject().getAsJsonObject(kind).entrySet().forEach(one -> collect(one.getValue().getAsJsonObject(), lines));
                }
            }
        }
        try (Stream<Path> bosses = Files.list(DATA.resolve("bosses"))) {
            for (Path boss : bosses.toList()) {
                JsonObject stones = read(boss).getAsJsonObject().getAsJsonObject("stones");
                if (stones != null) stones.getAsJsonArray("freed").forEach(line -> lines.put(line.getAsString(), ""));
            }
        }
        for (Defence defence : DefenceFilesTest.defences().values()) DefenceFilesTest.calls(defence).forEach(line -> lines.put(line, ""));
        for (Escort escort : EscortFilesTest.escorts().values()) EscortFilesTest.words(escort).forEach(line -> lines.put(line, ""));
        return lines;
    }

    private static void collect(JsonObject person, Map<String, String> lines) {
        if (!person.has("says")) return;
        for (JsonElement line : person.getAsJsonArray("says")) {
            boolean plain = line.isJsonPrimitive();
            String when = plain || !line.getAsJsonObject().has("when") ? "" : line.getAsJsonObject().getAsJsonObject("when").get("type").getAsString();
            String key = plain ? line.getAsString() : line.getAsJsonObject().get("text").getAsString();
            assertEquals(null, lines.put(key, when), key + " is said twice");
        }
    }

    @Test
    void everyLineIsWrittenAndFitsAndOnlyACountSaysANumber() throws IOException {
        Map<String, String> lines = lines();
        for (String lang : List.of("ko_kr", "en_us")) {
            JsonObject words = read(RESOURCES.resolve("assets/rpgmod/lang/" + lang + ".json")).getAsJsonObject();
            lines.forEach((key, when) -> {
                assertTrue(words.has(key), lang + " is missing " + key);
                String text = words.get(key).getAsString();
                assertTrue(!text.contains("%s") || when.equals("rpgmod:hunted"), key + " has a number nothing counts");
                int width = text.codePoints().map(c -> c == ' ' ? 4 : c < 0x250 ? 6 : 9).sum();
                assertTrue(width <= WORDS, key + " is " + width + " wide: " + text);
            });
            Set<String> written = new TreeSet<>(words.keySet().stream().filter(key -> key.startsWith("say.")).toList());
            assertEquals(new TreeSet<>(lines.keySet()), written, "lines nobody says in " + lang);
        }
    }

    @Test
    void everyoneHasRoomWhereTheyStandAndWalk() throws IOException {
        for (Map.Entry<String, JsonObject> file : towns().entrySet()) {
            Town town = Town.parse(withoutConditions(file.getValue()));
            Map<Vec3, String> blocks = PlaceBlocks.of(town.place());
            Vec3 ground = new Vec3(town.ground().x(), 0, town.ground().z());
            int street = 1 + (int) blocks.keySet().stream().filter(b -> b.x == ground.x && b.z == ground.z && !soft(blocks.get(b))).mapToDouble(b -> b.y).max().orElseThrow();
            town.people().forEach((name, person) -> {
                String who = file.getKey() + " " + name;
                assertTrue(Files.exists(RESOURCES.resolve("assets/rpgmod/textures/entity/npc/" + person.skin() + ".png")), who + " has no skin " + person.skin());
                List<Vec3> way = person.walk().stream().map(s -> new Vec3(s.x() + 0.5, street, s.z() + 0.5)).toList();
                if (person.sits()) {
                    String seat = blocks.getOrDefault(new Vec3(person.walk().getFirst().x(), street, person.walk().getFirst().z()), "");
                    assertTrue(seat.endsWith("_stairs"), who + " sits on " + seat);
                    return;
                }
                for (int i = 0; i < way.size(); i++) {
                    Vec3 from = way.get(Math.max(0, i - 1));
                    int steps = (int) (from.distanceTo(way.get(i)) * 4) + 1;
                    for (int k = 0; k <= steps; k++) room(blocks, from.lerp(way.get(i), (double) k / steps), who);
                }
            });
        }
    }

    /** For someone who stands at that column of a place's plan, on the street there. */
    static void roomAt(String place, int x, int z, String who) throws IOException {
        Map<Vec3, String> blocks = PlaceBlocks.of(place);
        double street = 1 + blocks.keySet().stream().filter(b -> b.x == x && b.z == z && !soft(blocks.get(b))).mapToDouble(b -> b.y).max().orElseThrow();
        room(blocks, new Vec3(x + 0.5, street, z + 0.5), who);
    }

    /** For someone up in a building: the ground their floor is counted from is under the open sky, and there is a floor. */
    static void roomOn(Floor floor, String place, int x, int z, String who) throws IOException {
        Map<Vec3, String> blocks = PlaceBlocks.of(place);
        double open = 1 + blocks.keySet().stream().filter(b -> b.x == floor.ground().x() && b.z == floor.ground().z() && !soft(blocks.get(b))).mapToDouble(b -> b.y).max().orElseThrow();
        room(blocks, new Vec3(x + 0.5, open + floor.up(), z + 0.5), who);
    }

    /** From the eyes of whoever stands at the first spot, nothing hides the head and the chest of someone at the second. */
    static void inSight(String place, Line.Spot from, Line.Spot to) throws IOException {
        Map<Vec3, String> blocks = PlaceBlocks.of(place);
        Vec3 eyes = new Vec3(from.x() + 0.5, 1 + 1.62, from.z() + 0.5);
        for (double up : new double[] {1, 1.7}) {
            Vec3 there = new Vec3(to.x() + 0.5, 1 + up, to.z() + 0.5);
            for (double t = 0; t < 1; t += 0.005) {
                Vec3 at = eyes.lerp(there, t);
                String block = blocks.getOrDefault(new Vec3(Math.floor(at.x), Math.floor(at.y), Math.floor(at.z)), "minecraft:air");
                assertTrue(soft(block), block + " at " + at + " hides whoever stands at " + to);
            }
        }
    }

    /** Ground under the feet, and nothing where the body is. */
    private static void room(Map<Vec3, String> blocks, Vec3 at, String who) {
        for (double dx : new double[] {-0.3, 0.3}) {
            for (double dz : new double[] {-0.3, 0.3}) {
                Vec3 cell = new Vec3(Math.floor(at.x + dx), at.y, Math.floor(at.z + dz));
                for (int up = 0; up < 2; up++) {
                    String there = blocks.getOrDefault(cell.add(0, up, 0), "minecraft:air");
                    assertTrue(soft(there), who + " runs into " + there + " at " + cell);
                }
                assertFalse(soft(blocks.getOrDefault(cell.add(0, -1, 0), "minecraft:air")), who + " walks on air at " + cell);
            }
        }
    }

    static boolean soft(String block) {
        return SOFT.matcher(block).matches();
    }

    @Test
    void someoneEitherStaysOrWalks() {
        String town = "{\"place\": \"p\", \"ground\": [0, 0], \"people\": {\"a\": %s}}";
        for (String broken : List.of("{\"skin\": \"s\"}", "{\"at\": [0, 0], \"walk\": [[0, 0], [1, 0]], \"skin\": \"s\"}", "{\"walk\": [[0, 0]], \"skin\": \"s\"}",
                "{\"walk\": [[0, 0], [0, 0]], \"skin\": \"s\"}", "{\"walk\": [[0, 0], [1, 0]], \"sits\": true, \"skin\": \"s\"}", "{\"at\": [0, 0]}")) {
            assertThrows(IllegalArgumentException.class, () -> Town.parse(JsonParser.parseString(town.formatted(broken))), broken);
        }
    }

    @Test
    void aWayGoesThereAndBackOrRound() {
        RandomSource random = RandomSource.create(5);
        Route there = new Route(List.of(new Vec3(0, 0, 0), new Vec3(10, 0, 0), new Vec3(10, 0, 5)), 0);
        assertEquals(-90, there.yaw(), 0.01);
        double farthest = 0;
        int stood = 0;
        Vec3 before = there.at();
        for (int i = 0; i < 2000; i++) {
            if (!there.walk(0.1, random)) stood++;
            assertTrue(there.at().distanceTo(before) <= 0.1001, "jumps at " + before);
            assertTrue(there.at().z < 1e-6 || there.at().x > 10 - 1e-6, "leaves the way at " + there.at());
            before = there.at();
            farthest = Math.max(farthest, there.at().z);
        }
        assertEquals(5, farthest, 1e-6);
        assertTrue(stood > 40, "they should rest at the ends");
        List<Vec3> square = List.of(new Vec3(0, 0, 0), new Vec3(4, 0, 0), new Vec3(4, 0, 4), new Vec3(0, 0, 4), new Vec3(0, 0, 0));
        assertEquals(new Vec3(4, 0, 4), new Route(square, 0.5).at());
        Route round = new Route(square, 0);
        for (int i = 0; i < 100000 && round.at().z == 0; i++) round.walk(0.1, random);
        assertTrue(round.at().x > 3.9, "round always goes the same way");
    }
}
