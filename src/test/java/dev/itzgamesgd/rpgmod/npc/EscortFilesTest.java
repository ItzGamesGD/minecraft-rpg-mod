package dev.itzgamesgd.rpgmod.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Decision 0071: whoever goes along with a cart is written down fully, and has room where it arrives. */
class EscortFilesTest {
    private static final Path RESOURCES = Path.of("src/main/resources");

    static Map<String, Escort> escorts() throws IOException {
        Map<String, Escort> found = new TreeMap<>();
        try (Stream<Path> files = Files.list(RESOURCES.resolve("data/rpgmod/escorts"))) {
            for (Path file : files.toList()) found.put(file.getFileName().toString().replace(".json", ""), Escort.parse(JsonParser.parseString(Files.readString(file))));
        }
        return found;
    }

    /** All that is said on the way. */
    static List<String> words(Escort escort) {
        return Stream.of(escort.spoken().map(Escort.Spoken::text), Stream.of(escort.calls(), escort.breaks()), escort.attacks().stream().flatMap(attack -> attack.thief().stream()).map(Escort.Thief::says))
                .flatMap(all -> all).toList();
    }

    @Test
    void everyoneHasASkinAndANameAndRoomToArrive() throws IOException {
        String layout = Files.readString(RESOURCES.resolve("data/rpgmod/worldgen/world_preset/rpg.json"));
        for (Map.Entry<String, Escort> file : escorts().entrySet()) {
            Escort escort = file.getValue();
            assertTrue(layout.contains("\"id\": \"" + escort.trail() + "\""), file.getKey() + " goes along unknown " + escort.trail());
            Map<String, String> people = new TreeMap<>(Map.of(escort.driver().name(), escort.driver().skin()));
            escort.guards().forEach(guard -> people.put(guard.looks().name(), guard.looks().skin()));
            for (String skin : people.values()) assertTrue(Files.exists(RESOURCES.resolve("assets/rpgmod/textures/entity/npc/" + skin + ".png")), "no skin " + skin);
            for (String lang : List.of("ko_kr", "en_us")) {
                JsonObject lines = JsonParser.parseString(Files.readString(RESOURCES.resolve("assets/rpgmod/lang/" + lang + ".json"))).getAsJsonObject();
                people.keySet().forEach(name -> assertTrue(lines.has(name), lang + " is missing " + name));
            }
            Escort.Arrival end = escort.arrives();
            TownsfolkFilesTest.roomAt(end.place(), end.at().x(), end.at().z(), "whoever arrives");
            // The cart is two wide, and its horse goes before it.
            double turned = Math.toRadians(end.cartYaw());
            for (int ahead = -2; ahead <= 5; ahead++) {
                int x = (int) Math.round(end.cart().x() - ahead * Math.sin(turned)), z = (int) Math.round(end.cart().z() + ahead * Math.cos(turned));
                TownsfolkFilesTest.roomAt(end.place(), x, z, "the cart");
            }
        }
    }

    @Test
    void theAttacksAreOnTheWayOneAfterTheOther() {
        String file = """
                {"trail": "t", "from": 10, "to": 50, "cart": ["c"], "driver": {"name": "n", "skin": "s", "horse": "brown"}, "holds": 5, "greets": ["g"], "calls": "c", "breaks": "b",
                 "attacks": [%s], "arrives": {"place": "p", "at": [0, 0], "yaw": 0, "cart": [1, 1], "cart_yaw": 0}}""";
        String attack = "{\"at\": %d, \"begins\": \"b\", \"won\": \"w\", \"parties\": [{\"from\": [9, -4], \"mobs\": [\"a:b\"]}]}";
        Escort two = Escort.parse(JsonParser.parseString(file.formatted(attack.formatted(20) + "," + attack.formatted(30))));
        assertEquals(new Escort.Beside(9, -4), two.attacks().getFirst().parties().getFirst().from());
        for (String broken : List.of(attack.formatted(30) + "," + attack.formatted(20), attack.formatted(10), attack.formatted(50), attack.formatted(20).replace("\"a:b\"", ""))) {
            assertThrows(IllegalArgumentException.class, () -> Escort.parse(JsonParser.parseString(file.formatted(broken))), broken);
        }
    }

    @Test
    void whoeverGoesAlongCanSpeak() {
        String file = """
                {"trail": "t", "from": 10, "to": 50, "cart": ["c"], "driver": {"name": "n", "skin": "s", "horse": "brown"}, "holds": 5, "greets": ["g", {"says": "g2", "by": "friend"}], "calls": "c", "breaks": "b",
                 "guards": [{"name": "f", "skin": "%s", "hand": "a:b", "shield": false, "at": [1, 2]}], "words": [{"at": 15, "says": "w", "by": "friend"}],
                 "attacks": [{"at": 20, "begins": "b", "won": ["w1", {"says": "w2", "by": "friend"}], "parties": [{"from": [9, -4], "mobs": ["a:b"]}]}],
                 "arrives": {"place": "p", "at": [0, 0], "yaw": 0, "cart": [1, 1], "cart_yaw": 0}}""";
        Escort escort = Escort.parse(JsonParser.parseString(file.formatted("friend")));
        assertEquals(List.of("g", "g2", "w", "b", "w1", "w2", "c", "b"), words(escort));
        assertEquals(List.of("g2", "w", "w2"), escort.spoken().filter(spoken -> spoken.by().equals(java.util.Optional.of("friend"))).map(Escort.Spoken::text).toList());
        assertThrows(IllegalArgumentException.class, () -> Escort.parse(JsonParser.parseString(file.formatted("stranger"))), "nobody of that name goes along");
    }
}
