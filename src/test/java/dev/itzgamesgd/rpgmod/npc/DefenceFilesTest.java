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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Decision 0070: whoever defends a place has room there, and so do those who come for it. */
class DefenceFilesTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path DATA = RESOURCES.resolve("data/rpgmod");

    static Map<String, Defence> defences() throws IOException {
        Map<String, Defence> found = new TreeMap<>();
        try (Stream<Path> files = Files.list(DATA.resolve("defences"))) {
            for (Path file : files.toList()) found.put(file.getFileName().toString().replace(".json", ""), Defence.parse(read(file)));
        }
        return found;
    }

    private static JsonElement read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file));
    }

    /** All that is said in the nights; what is said by day are lines like any other. */
    static List<String> calls(Defence defence) {
        Stream<String> openings = openings(defence).flatMap(opening -> Stream.concat(Stream.of(opening.beginsAgain()),
                Stream.of(opening.lines(), opening.again()).flatMap(List::stream).map(Defence.Said::text)));
        return Stream.concat(openings, defence.nights().stream().flatMap(night -> Stream.concat(Stream.of(night.begins(), night.won()), night.waves().stream().map(Defence.Wave::says)))).toList();
    }

    private static Stream<Defence.Opening> openings(Defence defence) {
        return defence.nights().stream().flatMap(night -> night.opening().stream());
    }

    @Test
    void everyoneHasRoomAndASkinAndAName() throws IOException {
        for (Map.Entry<String, Defence> file : defences().entrySet()) {
            Defence defence = file.getValue();
            Map<String, Defence.Person> everyone = new TreeMap<>(defence.people());
            openings(defence).forEach(opening -> everyone.putAll(opening.strangers()));
            for (Map.Entry<String, Defence.Person> person : everyone.entrySet()) {
                Defence.Person who = person.getValue();
                TownsfolkFilesTest.roomAt(defence.place(), who.post().at().x(), who.post().at().z(), person.getKey());
                assertTrue(Files.exists(RESOURCES.resolve("assets/rpgmod/textures/entity/npc/" + who.skin() + ".png")), "no skin " + who.skin());
            }
            TownsfolkFilesTest.roomAt(defence.place(), defence.wakes().at().x(), defence.wakes().at().z(), "whoever fell");
            for (Defence.Night night : defence.nights()) {
                for (Defence.Wave wave : night.waves()) {
                    for (Defence.Party party : wave.parties()) {
                        for (Line.Spot spot : List.of(party.from(), party.to())) TownsfolkFilesTest.roomAt(defence.place(), spot.x(), spot.z(), wave.says());
                    }
                }
            }
            for (String lang : List.of("ko_kr", "en_us")) {
                JsonObject words = read(RESOURCES.resolve("assets/rpgmod/lang/" + lang + ".json")).getAsJsonObject();
                Stream.of(everyone.values().stream().map(Defence.Person::name), defence.nights().stream().map(Defence.Night::name), defence.fell().stream()).flatMap(names -> names)
                        .forEach(key -> assertTrue(words.has(key), lang + " is missing " + key));
            }
        }
    }

    /** Decision 0072: whoever listens in has a place to hide near by, and the fighter steps out of where he stood. */
    @Test
    void anOpeningTurnsIntoTheFight() throws IOException {
        int found = 0;
        for (Defence defence : defences().values()) {
            for (Defence.Night night : defence.nights()) {
                if (night.opening().isEmpty()) continue;
                found++;
                Defence.Opening opening = night.opening().get();
                TownsfolkFilesTest.roomAt(defence.place(), opening.hides().at().x(), opening.hides().at().z(), "whoever listens in");
                for (Defence.Post post : opening.stands().values()) TownsfolkFilesTest.roomAt(defence.place(), post.at().x(), post.at().z(), "whoever plays along");
                Defence.Post fighter = opening.strangers().get(opening.fighter()).post();
                assertEquals(fighter.at(), night.waves().getFirst().parties().getFirst().from(), "he does not jump");
                List<Defence.Post> seen = new ArrayList<>(opening.stands().values());
                opening.strangers().values().forEach(stranger -> seen.add(stranger.post()));
                for (Defence.Post post : seen) TownsfolkFilesTest.inSight(defence.place(), opening.hides().at(), post.at());
                for (Defence.Person stranger : opening.strangers().values()) {
                    double far = Math.hypot(stranger.post().at().x() - opening.hides().at().x(), stranger.post().at().z() - opening.hides().at().z());
                    assertTrue(far > 10 && far < 24, "heard from the hiding place, but not beside it: " + far);
                }
            }
        }
        assertEquals(1, found);
    }

    @Test
    void everyNightIsPlayed() throws IOException {
        TreeSet<String> played = new TreeSet<>();
        try (Stream<Path> files = Files.list(DATA.resolve("quests"))) {
            for (Path file : files.toList()) {
                for (JsonElement stage : read(file).getAsJsonObject().getAsJsonArray("stages")) {
                    JsonObject json = stage.getAsJsonObject();
                    if (json.get("event").getAsString().equals("rpgmod:defended")) {
                        played.add(json.getAsJsonObject("match").get("defence").getAsString() + " " + json.getAsJsonObject("match").get("night").getAsString());
                    }
                }
            }
        }
        TreeSet<String> there = new TreeSet<>();
        defences().forEach((id, defence) -> {
            for (int night = 1; night <= defence.nights().size(); night++) there.add(id + " " + night);
        });
        assertEquals(there, played);
    }

    @Test
    void aNightNeedsAWaveAndSomeoneWhoSpeaks() {
        String file = "{\"place\": \"p\", \"people\": {\"a\": {\"name\": \"n\", \"at\": [0, 0], \"yaw\": 0, \"skin\": \"s\", \"hand\": \"i\"}}, \"speaker\": \"%s\","
                + " \"wakes\": {\"at\": [0, 0], \"yaw\": 0}, \"nights\": [{\"name\": \"n\", \"begins\": \"b\", \"won\": \"w\", \"waves\": [%s]}]}";
        String wave = "{\"says\": \"s\", \"parties\": [{\"from\": [0, 0], \"to\": [1, 1], \"mobs\": [%s]}]}";
        assertEquals(1, Defence.parse(JsonParser.parseString(file.formatted("a", wave.formatted("\"a:b\"")))).nights().size());
        for (String broken : List.of(file.formatted("a", ""), file.formatted("b", wave.formatted("\"a:b\"")), file.formatted("a", wave.formatted("")))) {
            assertThrows(IllegalArgumentException.class, () -> Defence.parse(JsonParser.parseString(broken)), broken);
        }
    }
}
