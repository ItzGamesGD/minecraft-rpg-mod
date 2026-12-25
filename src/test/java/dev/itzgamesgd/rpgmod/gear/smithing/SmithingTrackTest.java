package dev.itzgamesgd.rpgmod.gear.smithing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Decisions 0021 and 0051: what a smithing file says, and what is refused. */
class SmithingTrackTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final String COST = "\"money\": {\"gold\": 5}, \"materials\": {\"iron_scrap\": 2}";
    private static final String WAY = ", \"breakthrough\": {" + COST + "}";

    /** The quests bring it along in the game. */
    @BeforeAll
    static void conditions() {
        Rules.condition("rpgmod:quest_finished", fields -> {
            fields.text("quest");
            return player -> false;
        });
    }

    private static SmithingTrack parse(String json) {
        return SmithingTrack.parse(JsonParser.parseString(json));
    }

    private static String step(double attack) {
        return "{\"attack\": " + attack + ", " + COST + "}";
    }

    private static String tier(double attack, String more, String... steps) {
        return "{\"name\": \"t\", \"rune_grade\": 1, \"attack\": " + attack + ", \"steps\": [" + String.join(",", steps) + "]" + more + "}";
    }

    private static String track(String... tiers) {
        return "{\"model\": \"m\", \"cracked_model\": \"c\", \"tiers\": [" + String.join(",", tiers) + "]}";
    }

    @Test
    void theSwordGoesToTenTwiceAndGrowsInLeaps() throws IOException {
        SmithingTrack track = parse(Files.readString(RESOURCES.resolve("data/rpgmod/smithing/swordsman.json")));
        assertEquals(List.of(10, 10), track.tiers().stream().map(SmithingTrack.Tier::maxLevel).toList());
        for (SmithingTrack.Tier tier : track.tiers()) {
            for (int level : new int[] {3, 6, 10}) {
                double leap = tier.attack(level) - tier.attack(level - 1);
                assertTrue(leap > tier.attack(level - 1) - tier.attack(level - 2), tier.name() + " +" + level + " should be a leap");
            }
        }
        // The first step is what the first quest and the way to it pay for.
        assertEquals(new SmithingTrack.Cost(Map.of("gold", 50), Map.of("iron_scrap", 5)), track.tiers().getFirst().next(0).cost());
    }

    @Test
    void attackIsTheTotalOfTheLevelAndACrackTakesNothingFromIt() {
        SmithingTrack track = parse(track(tier(0, WAY, step(1), step(2.5)), tier(3, "", step(4))));
        SmithingTrack.Cost cost = new SmithingTrack.Cost(Map.of("gold", 5), Map.of("iron_scrap", 2));
        assertEquals(new SmithingTrack.Step(1, cost, Optional.empty()), track.tiers().getFirst().next(0));
        assertEquals(Optional.of(new SmithingTrack.Breakthrough(Optional.empty(), Optional.empty(), cost)), track.tiers().getFirst().breakthrough());
        assertEquals(0, track.attack(WeaponState.NEW));
        assertEquals(1, track.attack(new WeaponState(1, false)));
        assertEquals(2.5, track.attack(new WeaponState(2, false)));
        assertEquals(2.5, track.attack(new WeaponState(2, true)));
        assertEquals(3, track.attack(new WeaponState(1, 0, false)));
        assertEquals(4, track.attack(new WeaponState(1, 1, false)));
        assertEquals(2.5, track.attack(new WeaponState(9, false)), "a level above a shortened tier counts as its last");
        assertEquals(4, track.attack(new WeaponState(5, 9, false)), "and so does a tier above a shortened track");
    }

    @Test
    void brokenTracksAreRefused() {
        parse(track(tier(0, "", step(1))));
        for (String broken : new String[] {
                "{\"tiers\": [" + tier(0, "", step(1)) + "]}",
                "{\"model\": \"m\", \"tiers\": [" + tier(0, "", step(1)) + "]}",
                track(),
                track(tier(0, "")),
                track(tier(0, "", step(2), step(2))),
                track(tier(2, "", step(2))),
                // No way to the second tier, a way to nowhere, and a second tier that would be weaker.
                track(tier(0, "", step(1)), tier(1, "", step(2))),
                track(tier(0, WAY, step(1))),
                track(tier(0, WAY, step(3)), tier(2, "", step(4))),
                // What is missing has to be told, and nothing else.
                track(tier(0, WAY.replace("}}", "}, \"message\": \"m\"}"), step(1)), tier(1, "", step(2))),
                track(tier(0, WAY.replace("}}", "}, \"when\": {\"type\": \"rpgmod:unlocked\", \"unlock\": \"x\"}}"), step(1)), tier(1, "", step(2)))}) {
            assertThrows(IllegalArgumentException.class, () -> parse(broken), broken);
        }
    }

    /** Decision 0073. */
    @Test
    void upgradesOpenTechniquesForGood() throws IOException {
        SmithingTrack track = parse(Files.readString(RESOURCES.resolve("data/rpgmod/smithing/swordsman.json")));
        assertEquals(List.of(), track.opened(new WeaponState(2, false)));
        assertEquals(List.of("wide_slash"), track.opened(new WeaponState(3, false)));
        assertEquals(List.of("wide_slash", "sword_wave"), track.opened(new WeaponState(9, false)));
        assertEquals(List.of("wide_slash", "sword_wave", "last_blow"), track.opened(new WeaponState(10, false)));
        assertEquals(List.of("wide_slash", "sword_wave", "last_blow"), track.opened(new WeaponState(1, 0, false)), "a breakthrough takes none away");
    }

    @Test
    void aCostThatIsNotAWholeNumberAboveZeroIsRefusedNotCut() {
        for (String cost : new String[] {"\"money\": {\"gold\": 50.9}, \"materials\": {}", "\"money\": {\"gold\": -1}, \"materials\": {}", "\"money\": 50, \"materials\": {}",
                "\"money\": {}, \"materials\": {\"iron_scrap\": 2.5}", "\"money\": {}, \"materials\": {\"iron_scrap\": 0}", "\"money\": {\"gold\": \"many\"}, \"materials\": {}"}) {
            assertThrows(IllegalArgumentException.class, () -> parse(track(tier(0, "", "{\"attack\": 1, " + cost + "}"))), cost);
        }
    }

    @Test
    void everyMessageCurrencyMaterialAndTierHasAKoreanAndAnEnglishName() throws IOException {
        SmithingTrack track = parse(Files.readString(RESOURCES.resolve("data/rpgmod/smithing/swordsman.json")));
        for (String language : new String[] {"ko_kr", "en_us"}) {
            JsonObject lang = JsonParser.parseString(Files.readString(RESOURCES.resolve("assets/rpgmod/lang/" + language + ".json"))).getAsJsonObject();
            for (Smithing.Outcome outcome : Smithing.Outcome.values()) {
                if (outcome == Smithing.Outcome.DONE) continue;
                String key = "message.rpgmod.smith." + outcome.name().toLowerCase(java.util.Locale.ROOT);
                assertTrue(lang.has(key), language + " is missing " + key);
            }
            for (SmithingTrack.Tier tier : track.tiers()) {
                assertTrue(lang.has(tier.name()), language + " is missing " + tier.name());
                tier.breakthrough().flatMap(SmithingTrack.Breakthrough::message).ifPresent(key -> assertTrue(lang.has(key), language + " is missing " + key));
            }
            for (String folder : new String[] {"materials", "currencies"}) {
                try (Stream<Path> files = Files.list(RESOURCES.resolve("data/rpgmod/" + folder))) {
                    for (Path file : files.toList()) {
                        String key = JsonParser.parseString(Files.readString(file)).getAsJsonObject().get("name").getAsString();
                        assertTrue(lang.has(key), language + " is missing " + key);
                    }
                }
            }
        }
    }
}
