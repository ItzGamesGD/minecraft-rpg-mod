package dev.itzgamesgd.rpgmod.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Decision 0057: the people of the story exist, are where the world has room, and every scene belongs to a quest's stage. */
class SceneFilesTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path DATA = RESOURCES.resolve("data/rpgmod");

    static Map<String, Scene> scenes() throws IOException {
        Map<String, Scene> found = new TreeMap<>();
        try (Stream<Path> files = Files.list(DATA.resolve("scenes"))) {
            for (Path file : files.toList()) found.put(file.getFileName().toString().replace(".json", ""), Scene.parse(TownsfolkFilesTest.withoutConditions(read(file))));
        }
        return found;
    }

    private static JsonElement read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file));
    }

    @Test
    void theirSkinsNamesAndPlacesExist() throws IOException {
        String layout = Files.readString(DATA.resolve("worldgen/world_preset/rpg.json"));
        for (Map.Entry<String, Scene> file : scenes().entrySet()) {
            String person = file.getValue().person();
            Path known = DATA.resolve("companions/" + person + ".json");
            String skin = Files.exists(known) && read(known).getAsJsonObject().has("skin") ? read(known).getAsJsonObject().get("skin").getAsString() : person;
            assertTrue(Files.exists(RESOURCES.resolve("assets/rpgmod/textures/entity/npc/" + skin + ".png")), "no skin for " + person);
            for (String lang : List.of("ko_kr", "en_us")) {
                assertTrue(read(RESOURCES.resolve("assets/rpgmod/lang/" + lang + ".json")).getAsJsonObject().has("npc.rpgmod." + person), lang + " has no name for " + person);
            }
            List<String> named = switch (file.getValue().move()) {
                case Scene.Move.Come come -> Stream.concat(come.trail().stream(), come.start().stream().map(Scene.Start::place)).toList();
                case Scene.Move.Lead lead -> List.of(lead.trail());
                case Scene.Move.Go go -> List.of(go.place());
                case Scene.Move.Along along -> along.stays().stream().map(Scene.Start::place).toList();
            };
            named = Stream.concat(named.stream(), file.getValue().talks().stream().flatMap(talk -> talk.toward().stream())
                    .flatMap(toward -> switch (toward) {
                        case Scene.Toward.Place at -> Stream.of(at.place());
                        case Scene.Toward.Road at -> Stream.of(at.trail());
                        case Scene.Toward.Seen at -> {
                            assertTrue(Files.exists(DATA.resolve("sights/" + at.sight() + ".json")), file.getKey() + " points at unknown " + at.sight());
                            yield Stream.empty();
                        }
                    })).toList();
            for (String id : named) assertTrue(layout.contains("\"id\": \"" + id + "\""), file.getKey() + " names unknown " + id);
        }
    }

    @Test
    void whoeverGoesSomewhereHasRoomThere() throws IOException {
        for (Map.Entry<String, Scene> file : scenes().entrySet()) {
            if (!(file.getValue().move() instanceof Scene.Move.Go go)) continue;
            if (go.floor().isPresent()) TownsfolkFilesTest.roomOn(go.floor().get(), go.place(), go.at().x(), go.at().z(), file.getKey());
            else TownsfolkFilesTest.roomAt(go.place(), go.at().x(), go.at().z(), file.getKey());
        }
    }

    @Test
    void everySceneIsPlayedAndEveryPlayedOneIsThere() throws IOException {
        TreeSet<String> played = new TreeSet<>();
        try (Stream<Path> files = Files.list(DATA.resolve("quests"))) {
            for (Path file : files.toList()) {
                for (JsonElement stage : read(file).getAsJsonObject().getAsJsonArray("stages")) {
                    JsonObject json = stage.getAsJsonObject();
                    if (json.has("scene")) played.add(json.get("scene").getAsString());
                    if (json.has("match") && json.getAsJsonObject("match").has("scene")) played.add(json.getAsJsonObject("match").get("scene").getAsString());
                    if (json.get("event").getAsString().equals("rpgmod:scene_told")) {
                        String scene = json.getAsJsonObject("match").get("scene").getAsString();
                        assertTrue(!scenes().get(scene).there().isEmpty(), scene + " never comes to an end, for nobody says anything");
                    }
                }
            }
        }
        assertEquals(played, new TreeSet<>(scenes().keySet()));
    }

    /** Decision 0085. */
    @Test
    void someoneWhoGoesAlongTalksInPassing() {
        String along = "{\"person\": \"p\", \"move\": {\"type\": \"along\", \"stays\": [{\"place\": \"a\", \"blocks\": 60}]%s}, \"talks\": [%s]}";
        String asks = "{\"text\": \"b\", \"answers\": [{\"label\": \"yes\", \"says\": \"c\"}, {\"label\": \"no\", \"says\": \"d\"}]}";
        Scene scene = Scene.parse(JsonParser.parseString(along.formatted(", \"hand\": \"minecraft:iron_sword\"", "{\"says\": [\"a\", " + asks + "]}, {\"after\": 0, \"toward\": {\"sight\": \"r\"}, \"says\": \"e\"}")));
        assertEquals(1, ((Scene.Move.Along) scene.move()).power());
        assertEquals(Optional.of(new Scene.Toward.Seen("r")), scene.talks().get(1).toward());
        assertEquals(List.of(8, 0), scene.talks().stream().map(Scene.Moment::after).toList());
        // Whoever is asked something is given the time to answer, and nobody talks on.
        for (String broken : List.of(along.formatted("", "{\"says\": [" + asks + ", \"a\"]}"), along.formatted("", "{}"), along.formatted(", \"power\": 0", ""),
                along.formatted("", "{\"says\": \"a\", \"toward\": {\"at\": 3}}"),
                along.formatted("", "{\"says\": \"a\", \"toward\": {\"trail\": \"r\", \"place\": \"a\", \"at\": 3}}"), along.formatted("", "").replace("\"talks\"", "\"moving\""))) {
            assertThrows(IllegalArgumentException.class, () -> Scene.parse(JsonParser.parseString(broken)), broken);
        }
    }

    @Test
    void brokenOnesAreRefused() {
        String come = "{\"person\": \"p\", \"move\": {\"type\": \"come\", \"far\": 32%s}%s}";
        assertEquals(32, ((Scene.Move.Come) Scene.parse(JsonParser.parseString(come.formatted("", ""))).move()).far());
        for (String broken : List.of(come.formatted(", \"to\": 3", ""), come.formatted("", ", \"waiting\": [\"a\"]"), come.formatted("", ", \"brings\": {\"mobs\": [\"a:b\"]}"),
                come.formatted("", ", \"brings\": {\"mobs\": [\"a:b\"], \"with\": 1, \"after\": 1}, \"there\": [\"a\"]"),
                come.formatted("", ", \"moving\": []"), come.formatted("", ", \"says\": [\"a\"]"), "{\"person\": \"p\", \"move\": {\"type\": \"fly\"}}",
                "{\"person\": \"p\", \"move\": {\"type\": \"lead\", \"trail\": \"a\"}}", "{\"move\": {\"type\": \"come\", \"far\": 32}}")) {
            assertThrows(IllegalArgumentException.class, () -> Scene.parse(JsonParser.parseString(broken)), broken);
        }
    }
}
