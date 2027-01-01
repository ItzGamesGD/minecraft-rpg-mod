package dev.itzgamesgd.rpgmod.combat.mob;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.combat.fight.Blow;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Decision 0082: every kind of mob does something the others do not, and leaves time to answer it. */
class AttackPatternTest {
    private static final Path MOBS = Path.of("src/main/resources/data/rpgmod/mobs");

    private static JsonObject file(String mob) throws IOException {
        JsonObject json = JsonParser.parseString(Files.readString(MOBS.resolve(mob + ".json"))).getAsJsonObject();
        // Which weapon gets through is a condition of another module.
        json.remove("armor");
        // So are the quest and the level one has to reach first (decision 0110): put a core one in their place.
        JsonObject core = JsonParser.parseString("{\"type\": \"rpgmod:unlocked\", \"unlock\": \"test\"}").getAsJsonObject();
        if (json.has("blunt")) json.getAsJsonObject("blunt").add("until", core);
        if (json.has("habits")) json.getAsJsonArray("habits").forEach(habit -> {
            if (habit.getAsJsonObject().has("when")) habit.getAsJsonObject().add("when", core);
        });
        return json;
    }

    private static JsonObject raw(String mob) throws IOException {
        return JsonParser.parseString(Files.readString(MOBS.resolve(mob + ".json"))).getAsJsonObject();
    }

    private static void refused(String mob, Consumer<JsonObject> spoil) throws IOException {
        JsonObject json = file(mob);
        spoil.accept(json);
        assertThrows(IllegalArgumentException.class, () -> AttackPattern.parse(json), json::toString);
    }

    private static JsonObject habit(JsonObject json) {
        return json.getAsJsonArray("habits").get(0).getAsJsonObject();
    }

    @Test
    void noTwoKindsFightAlike() throws IOException {
        List<Path> files;
        try (Stream<Path> all = Files.list(MOBS)) {
            files = all.toList();
        }
        assertEquals(17, files.size());
        Set<String> ways = new HashSet<>();
        for (Path file : files) {
            String mob = file.getFileName().toString().replace(".json", "");
            AttackPattern pattern = AttackPattern.parse(file(mob));
            assertFalse(pattern.habits().isEmpty() && pattern.bursts().isEmpty(), mob + " only strikes");
            for (AttackPattern.Habit habit : pattern.habits()) {
                assertTrue(ways.add(habit.attack().animation() + " " + habit.attack().blows().getFirst().shape()), mob + " does what another one does");
                Blow first = habit.attack().blows().getFirst();
                assertTrue(first.at() >= (first.parryable() ? 10 : 16), mob + " gives too little time");
                assertTrue(habit.attack().length() - habit.attack().blows().getLast().until() >= 10, mob + " leaves no opening afterwards");
            }
            pattern.bursts().ifPresent(burst -> assertTrue(burst.after() >= 14, mob + " gives too little time"));
        }
    }

    /** Decision 0094: its front never opens by itself, and it turns more slowly than one walks around it. */
    @Test
    void oneGetsBehindTheKeeper() throws IOException {
        AttackPattern keeper = AttackPattern.parse(file("ruin_keeper"));
        AttackPattern.Shield shield = keeper.shield().orElseThrow();
        assertTrue(shield.always() && shield.degrees() >= 180 && shield.lets() <= 0.2);
        // Walking, at 4.3 blocks a second, on the circle its blow just reaches.
        double around = Math.toDegrees(4.3 / 20 / keeper.reach());
        assertTrue(keeper.turns() > 0 && keeper.turns() < around + 0.5, keeper.turns() + " against " + around);
        assertFalse(AttackPattern.parse(file("orc_shield")).shield().orElseThrow().always());
        assertEquals(0, AttackPattern.parse(file("orc_shield")).turns());
        // Only one that runs into something can run into a wall.
        assertTrue(AttackPattern.parse(file("ruin_goblin")).habits().getFirst().crashes() >= 40);
    }

    /**
     * Decision 0110: on the first road the forest goblins fight simply. One who only steps back gets out of the reach of
     * their plain blow in time, and their habits come one after another with the level.
     */
    @Test
    void theFirstRoadIsForThoseWhoOnlyStepBack() throws IOException {
        for (String mob : new String[] {"mossear_goblin", "oliveear_goblin", "coinpouch_goblin"}) {
            JsonObject raw = raw(mob);
            JsonObject until = raw.getAsJsonObject("blunt").getAsJsonObject("until");
            assertEquals("rpgmod:quest_finished", until.get("type").getAsString(), mob);
            assertEquals("first_road", until.get("quest").getAsString(), mob);
            AttackPattern pattern = AttackPattern.parse(file(mob));
            AttackPattern.Blunt blunt = pattern.blunt().orElseThrow();
            // Close enough to be struck is 1.2 blocks; one walks back at 4.3 blocks a second and answers in 5 ticks.
            double out = (pattern.reach() + 0.3 - 1.2) / 4.3 * 20 + 5;
            assertTrue(out <= blunt.strike() - 2, mob + " is out of reach only after " + out + " ticks");
            assertTrue(blunt.swing() - blunt.strike() > pattern.swing() - pattern.strike(), mob + " is not open for longer");
            for (AttackPattern.Habit habit : pattern.habits()) {
                assertTrue(habit.when().isPresent(), mob + " does its habit from the first level");
                // The warning is just long enough to read and no longer.
                assertTrue(habit.attack().blows().getFirst().at() <= 12, mob + " warns for too long");
            }
        }
        assertEquals(3, raw("mossear_goblin").getAsJsonArray("habits").get(0).getAsJsonObject().getAsJsonObject("when").get("level").getAsInt());
    }

    @Test
    void brokenOnesAreRefused() throws IOException {
        refused("bandit", json -> habit(json).remove("again"));
        refused("bandit", json -> habit(json).addProperty("every", 3));
        refused("bandit", json -> habit(json).addProperty("from", 11));
        refused("bandit", json -> habit(json).addProperty("colour", "red"));
        refused("bandit", json -> json.addProperty("strike_ticks", 3));
        refused("stonetouched_goblin", json -> json.getAsJsonObject("bursts").addProperty("after", 25));
        refused("mossear_goblin", json -> json.getAsJsonObject("blunt").addProperty("strike_ticks", 8));
        refused("mossear_goblin", json -> json.getAsJsonObject("blunt").addProperty("swing_ticks", 12));
        refused("mossear_goblin", json -> json.getAsJsonObject("blunt").remove("until"));
    }
}
