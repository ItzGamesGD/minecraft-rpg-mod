package dev.itzgamesgd.rpgmod.combat.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/** Decision 0038: a boss fights by its file, and a broken one is refused. */
class BossPlanTest {
    private static final Path RESOURCES = Path.of("src/main/resources");

    private static JsonObject file() {
        try {
            return JsonParser.parseString(Files.readString(RESOURCES.resolve("data/rpgmod/bosses/bandit_chief.json"))).getAsJsonObject();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static void refused(Consumer<JsonObject> spoil) {
        JsonObject json = file();
        spoil.accept(json);
        assertThrows(IllegalArgumentException.class, () -> BossPlan.parse(json), json::toString);
    }

    private static JsonObject attack(JsonObject json, String name) {
        return json.getAsJsonObject("attacks").getAsJsonObject(name);
    }

    @Test
    void theChiefHasOneAttackToParryAndOneToDodge() throws IOException {
        BossPlan plan = BossPlan.parse(file());
        assertTrue(plan.attacks().values().stream().anyMatch(BossPlan.Attack::parryable));
        assertTrue(plan.attacks().values().stream().anyMatch(a -> !a.parryable()));
        // The one that only a dodge or leaving helps against is announced the longest.
        int parry = plan.attacks().values().stream().filter(BossPlan.Attack::parryable).mapToInt(a -> a.strikes().getFirst()).max().orElseThrow();
        int dodge = plan.attacks().values().stream().filter(a -> !a.parryable()).mapToInt(a -> a.strikes().getFirst()).min().orElseThrow();
        assertTrue(dodge > parry);
        for (String lang : List.of("ko_kr", "en_us")) {
            String words = Files.readString(RESOURCES.resolve("assets/rpgmod/lang/" + lang + ".json"));
            for (String key : List.of("entity.rpgmod.bandit_chief", "bossbar.rpgmod.groggy", "bossbar.rpgmod.groggy.down", "death.attack.rpgmod.heavy_blow")) {
                assertTrue(words.contains("\"" + key + "\""), key + " in " + lang);
            }
        }
        assertTrue(Files.exists(RESOURCES.resolve("assets/rpgmod/textures/entity/bandit_chief.png")));
    }

    @Test
    void theChiefComesOutAtAPlaceTheMapHas() throws IOException {
        BossPlan.Site site = BossPlan.parse(file()).site().orElseThrow();
        String layout = Files.readString(RESOURCES.resolve("data/rpgmod/worldgen/world_preset/rpg.json"));
        assertTrue(layout.contains("\"id\": \"" + site.place() + "\""), site.place());
        // The quest asks for the same unlock, and the barrier gives the one that says it has been beaten.
        assertTrue(Files.readString(RESOURCES.resolve("data/rpgmod/quests/bandit_chief.json")).contains("\"" + site.callUnlock() + "\""));
        assertTrue(Files.readString(RESOURCES.resolve("data/rpgmod/barriers/forest.json")).contains("\"" + site.doneUnlock() + "\""));
    }

    @Test
    void brokenFilesAreRefused() {
        refused(j -> j.remove("health"));
        refused(j -> j.addProperty("arena", 2));
        refused(j -> j.getAsJsonObject("groggy").addProperty("full", 0));
        refused(j -> j.add("attacks", new JsonObject()));
        refused(j -> attack(j, "sweep").addProperty("then", "nothing"));
        refused(j -> attack(j, "smash").addProperty("then", "sweep"));
        refused(j -> attack(j, "sweep").addProperty("animation", "dance"));
        refused(j -> attack(j, "sweep").addProperty("shape", "square"));
        refused(j -> attack(j, "sweep").add("strikes", JsonParser.parseString("[3]")));
        refused(j -> attack(j, "double").add("strikes", JsonParser.parseString("[14, 18]")));
        refused(j -> attack(j, "sweep").addProperty("length", 14));
        refused(j -> attack(j, "sweep").remove("parryable"));
        refused(j -> attack(j, "sweep").remove("degrees"));
        refused(j -> j.getAsJsonObject("site").remove("for"));
        refused(j -> j.getAsJsonObject("site").add("entrance", JsonParser.parseString("[1, 0]")));
        refused(j -> j.getAsJsonObject("site").getAsJsonObject("minions").addProperty("at_start", 20));
    }

    @Test
    void aNewAttackNeedsOnlyTheFile() {
        JsonObject json = file();
        JsonObject more = attack(json, "sweep").deepCopy();
        more.addProperty("weight", 100000 / 100);
        more.add("strikes", JsonParser.parseString("[12, 22, 32]"));
        more.addProperty("length", 50);
        json.getAsJsonObject("attacks").add("triple", more);
        BossPlan plan = BossPlan.parse(json);
        assertEquals(List.of(12, 22, 32), plan.attacks().get("triple").strikes());
        assertEquals(Optional.of("triple"), new AttackPicker().pick(plan, 1, 2, n -> n - 1));
    }

    @Test
    void itPicksWhatReachesAndNeverTheSameThreeTimesRunning() {
        BossPlan plan = BossPlan.parse(file());
        Random random = new Random(1);
        AttackPicker picker = new AttackPicker();
        assertEquals(Optional.empty(), picker.pick(plan, 1, 9, random::nextInt));
        assertEquals(Optional.of("smash"), picker.pick(plan, 1, 4.5, random::nextInt));
        Set<String> seen = new HashSet<>();
        String last = "";
        int times = 0;
        for (int i = 0; i < 500; i++) {
            String next = picker.pick(plan, 1, 2, random::nextInt).orElseThrow();
            times = next.equals(last) ? times + 1 : 1;
            last = next;
            seen.add(next);
            assertFalse(times > 2, "three times " + next);
        }
        assertEquals(plan.attacks().keySet(), seen);
    }

    @Test
    void actionsSurviveTheWayToTheClient() {
        BossAction action = new BossAction("double", List.of(14, 24), 40);
        assertEquals(action, BossAction.decode(action.encode()));
        assertEquals(BossAction.NONE, BossAction.decode(BossAction.NONE.encode()));
        BossAction groggy = new BossAction(BossAction.GROGGY, List.of(), 80);
        assertEquals(groggy, BossAction.decode(groggy.encode()));
    }
}
