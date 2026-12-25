package dev.itzgamesgd.rpgmod.combat.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonParser;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** Decision 0035: how a pack's file is read. */
class PackTest {
    private static final String GOOD = """
            {"trail": "road", "at": 100, "side": -6, "spread": 4, "mobs": {"a:one": 2, "a:two": 1}, "respawn_seconds": 60}""";

    private static Pack parse(String json) {
        return Pack.parse(JsonParser.parseString(json));
    }

    @Test
    void everyMobIsAMember() {
        Pack pack = parse(GOOD);
        assertEquals(List.of(Identifier.parse("a:one"), Identifier.parse("a:one"), Identifier.parse("a:two")), pack.members());
        assertEquals(new Pack.Roadside("road", 100, -6), pack.spot());
        assertEquals(Optional.empty(), pack.when());
        assertEquals(60, pack.respawnSeconds());
    }

    /** Decision 0053. */
    @Test
    void aPackCanBeInAPlaceAndOnlyForSome() {
        Pack pack = parse("""
                {"place": "ground", "offset": [-12, 20], "spread": 4, "mobs": {"a:one": 1}, "respawn_seconds": 60,
                 "when": {"type": "rpgmod:unlocked", "unlock": "x"}}""");
        assertEquals(new Pack.InPlace("ground", -12, 20), pack.spot());
        assertEquals(true, pack.when().isPresent());
        for (String wrong : new String[] {"{\"place\": \"ground\", \"offset\": [1], ", "{\"place\": \"ground\", \"offset\": [1, 2], \"side\": 3, "}) {
            assertThrows(IllegalArgumentException.class, () -> parse(wrong + "\"spread\": 4, \"mobs\": {\"a:one\": 1}, \"respawn_seconds\": 60}"), wrong);
        }
    }

    @Test
    void whatMakesNoSenseIsRefused() {
        for (String[] change : new String[][] {{"\"at\": 100, ", ""}, {"100", "-1"}, {"100", "1.5"}, {"-6", "40"}, {"\"spread\": 4", "\"spread\": 0"},
                {"\"a:two\": 1", "\"a:two\": 0"}, {"\"a:two\": 1", "\"a:two\": 11"}, {"\"a:one\": 2, \"a:two\": 1", ""}, {"60", "0"}}) {
            assertThrows(IllegalArgumentException.class, () -> parse(GOOD.replace(change[0], change[1])), change[0] + " to " + change[1]);
        }
    }
}
