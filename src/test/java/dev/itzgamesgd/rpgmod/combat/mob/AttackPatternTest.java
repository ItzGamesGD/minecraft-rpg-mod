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
        return json;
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

    @Test
    void brokenOnesAreRefused() throws IOException {
        refused("bandit", json -> habit(json).remove("again"));
        refused("bandit", json -> habit(json).addProperty("every", 3));
        refused("bandit", json -> habit(json).addProperty("from", 11));
        refused("bandit", json -> habit(json).addProperty("colour", "red"));
        refused("bandit", json -> json.addProperty("strike_ticks", 3));
        refused("stonetouched_goblin", json -> json.getAsJsonObject("bursts").addProperty("after", 25));
    }
}
