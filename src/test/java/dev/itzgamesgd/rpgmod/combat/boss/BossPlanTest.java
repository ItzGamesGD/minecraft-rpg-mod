package dev.itzgamesgd.rpgmod.combat.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.combat.fight.Action;
import dev.itzgamesgd.rpgmod.combat.fight.Blow;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Decision 0038: a boss fights by its file, and a broken one is refused. */
class BossPlanTest {
    private static final Path RESOURCES = Path.of("src/main/resources");

    private static JsonObject file() {
        return file("bandit_chief");
    }

    private static JsonObject file(String boss) {
        try {
            return JsonParser.parseString(Files.readString(RESOURCES.resolve("data/rpgmod/bosses/" + boss + ".json"))).getAsJsonObject();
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

    private static List<String> all() throws IOException {
        try (Stream<Path> files = Files.list(RESOURCES.resolve("data/rpgmod/bosses"))) {
            return files.map(file -> file.getFileName().toString().replace(".json", "")).toList();
        }
    }

    @Test
    void everyBossHasOneAttackToParryAndOneToDodge() throws IOException {
        assertEquals(5, all().size());
        for (String boss : all()) answerable(boss);
    }

    private static void answerable(String boss) throws IOException {
        BossPlan plan = BossPlan.parse(file(boss));
        List<Blow> blows = plan.attacks().values().stream().flatMap(option -> option.attack().blows().stream()).toList();
        assertTrue(blows.stream().anyMatch(Blow::parryable));
        assertTrue(blows.stream().anyMatch(blow -> !blow.parryable()));
        plan.attacks().forEach((name, option) -> {
            int before = 0;
            for (Blow blow : option.attack().blows()) {
                // What only a dodge or leaving helps against is announced early, and lies still long enough to step out of it.
                if (!blow.parryable()) {
                    assertTrue(blow.at() - before >= 16, boss + " " + name + " gives too little time");
                    assertTrue(blow.at() - Math.max(before, blow.aims().map(ticks -> blow.at() - ticks).orElse(0)) >= 10, boss + " " + name + " follows for too long");
                }
                before = blow.until();
            }
            int opening = option.attack().length() - before;
            assertTrue(opening >= 10, boss + " " + name + " leaves no opening");
        });
        for (String lang : List.of("ko_kr", "en_us")) {
            String words = Files.readString(RESOURCES.resolve("assets/rpgmod/lang/" + lang + ".json"));
            for (String key : List.of("entity.rpgmod." + boss, "bossbar.rpgmod.groggy", "bossbar.rpgmod.groggy.down", "death.attack.rpgmod.heavy_blow")) {
                assertTrue(words.contains("\"" + key + "\""), key + " in " + lang);
            }
            plan.site().ifPresent(site -> Stream.of(site.comes(), site.falls()).forEach(said ->
                    said.ifPresent(key -> assertTrue(words.contains("\"" + key + "\""), key + " in " + lang))));
        }
        // The knight looks like the one who takes on the player, and the mercenary like the one who stood beside the buyer.
        assertTrue(Stream.of(plan.sparring() ? "npc/knight" : boss, "npc/" + boss).anyMatch(skin -> Files.exists(RESOURCES.resolve("assets/rpgmod/textures/entity/" + skin + ".png"))), boss);
    }

    /** Decision 0058: the first boss of the story is the easier one, and has no second phase. */
    @Test
    void theLeaderIsTheEasierOne() {
        BossPlan leader = BossPlan.parse(file("goblin_leader"));
        BossPlan chief = BossPlan.parse(file());
        assertTrue(leader.attacks().size() < chief.attacks().size());
        assertEquals(0, leader.secondPhaseAt());
        assertTrue(leader.site().isEmpty(), "a scene brings it");
        assertTrue(leader.attacks().values().stream().allMatch(option -> option.attack().blows().size() == 1), "one blow at a time");
        assertTrue(most(leader) < most(chief));
        assertTrue(first(leader, "sweep").damage() < first(chief, "sweep").damage() && first(leader, "sweep").at() > first(chief, "sweep").at());
    }

    private static double most(BossPlan plan) {
        return plan.attacks().values().stream().flatMap(option -> option.attack().blows().stream()).mapToDouble(Blow::damage).max().orElseThrow();
    }

    private static Blow first(BossPlan plan, String attack) {
        return plan.attacks().get(attack).attack().blows().getFirst();
    }

    /** Decision 0082: every boss does something that no other does. The knight of the training yard only teaches. */
    @Test
    void noTwoBossesFightAlike() throws IOException {
        Map<String, Set<String>> own = new HashMap<>();
        for (String boss : all()) {
            BossPlan plan = BossPlan.parse(file(boss));
            if (!plan.sparring()) own.put(boss, plan.attacks().values().stream().map(option -> option.attack().animation()).collect(Collectors.toSet()));
        }
        assertTrue(own.size() >= 3, own::toString);
        own.forEach((boss, has) -> {
            Set<String> only = new HashSet<>(has);
            own.forEach((other, theirs) -> {
                if (!other.equals(boss)) only.removeAll(theirs);
            });
            assertTrue(only.size() >= 2, boss + " has only " + only + " to itself");
        });
    }

    /** Decision 0082: three answers in a row and then another one. */
    @Test
    void aBlowMayDifferFromTheOthersOfItsAttack() {
        List<Blow> blows = BossPlan.parse(file("stone_mercenary")).attacks().get("flurry").attack().blows();
        assertEquals(List.of(true, true, true, false), blows.stream().map(Blow::parryable).toList());
        assertEquals(Blow.Shape.LINE, blows.getLast().shape());
        assertEquals(Blow.Shape.ARC, blows.getFirst().shape());
        assertTrue(blows.getLast().damage() > blows.getFirst().damage());
    }

    /** Decision 0072: what he can do only once the stone has taken hold of him reaches far, but one step aside is enough. */
    @Test
    void theStoneGivesTheMercenaryALine() {
        BossPlan plan = BossPlan.parse(file("stone_mercenary"));
        assertEquals(2, plan.attacks().get("stones").phase());
        Blow stones = first(plan, "stones");
        assertEquals(Blow.Shape.LINE, stones.shape());
        assertTrue(stones.stone());
        assertTrue(plan.secondPhaseAt() > 0 && !stones.parryable());
        assertTrue(stones.reach() > 2 * first(plan, "sweep").reach() && stones.width() < 4, "it is long and narrow");
        assertTrue(plan.health() > BossPlan.parse(file()).health(), "he comes long after the chief");
        JsonObject json = file("stone_mercenary");
        attack(json, "stones").remove("width");
        assertThrows(IllegalArgumentException.class, () -> BossPlan.parse(json));
    }

    /** Decision 0094: it fights from afar, more of it falls with every stone that breaks, and the stones are what one breaks. */
    @Test
    void theFallenElfKeepsItsDistance() {
        JsonObject json = file("fallen_elf");
        BossPlan plan = BossPlan.parse(json);
        BossPlan.Stones stones = plan.stones().orElseThrow();
        assertEquals(3, stones.count());
        assertEquals(0, plan.secondPhaseAt());
        assertTrue(plan.keepsOff() > 6 && plan.thrown().isPresent());
        assertTrue(stones.lets() < 0.5 && plan.groggy().damageTaken() > 1);
        for (int phase = 1; phase <= 3; phase++) {
            int now = phase;
            assertTrue(plan.attacks().values().stream().anyMatch(option -> option.phase() == now), "nothing new in " + phase);
        }
        assertTrue(plan.attacks().get("fade").attack().steps().stream().anyMatch(step -> step.way() == dev.itzgamesgd.rpgmod.combat.fight.Step.Way.AWAY));
        assertTrue(first(plan, "lash").more() == 2 && first(plan, "rain").more() > 2);
        // Between two circles of the ring there is room for somebody.
        Blow rain = first(plan, "rain");
        assertTrue(2 * rain.apart() * Math.sin(Math.PI / rain.more()) > 2 * rain.reach() + 0.5 && rain.apart() > 2 * rain.reach() + 0.5, "no gap");
        attack(json, "lash").addProperty("more", 3);
        assertThrows(IllegalArgumentException.class, () -> BossPlan.parse(json));
        JsonObject late = file("fallen_elf");
        attack(late, "rain").addProperty("phase", 4);
        assertThrows(IllegalArgumentException.class, () -> BossPlan.parse(late));
    }

    @Test
    void theChiefComesOutAtAPlaceTheMapHas() throws IOException {
        BossPlan.Site site = BossPlan.parse(file()).site().orElseThrow();
        String layout = Files.readString(RESOURCES.resolve("data/rpgmod/worldgen/world_preset/rpg.json"));
        assertTrue(layout.contains("\"id\": \"" + site.place() + "\""), site.place());
    }

    @Test
    void brokenFilesAreRefused() {
        refused(j -> j.remove("health"));
        refused(j -> j.addProperty("arena", 2));
        refused(j -> j.getAsJsonObject("groggy").addProperty("full", 0));
        refused(j -> j.add("attacks", new JsonObject()));
        refused(j -> attack(j, "sweep").addProperty("then", "nothing"));
        refused(j -> attack(j, "chop").addProperty("then", "sweep"));
        refused(j -> attack(j, "sweep").addProperty("animation", "dance"));
        refused(j -> attack(j, "sweep").addProperty("shape", "square"));
        refused(j -> attack(j, "sweep").add("strikes", JsonParser.parseString("[3]")));
        refused(j -> attack(j, "double").add("strikes", JsonParser.parseString("[14, 18]")));
        refused(j -> attack(j, "sweep").addProperty("length", 14));
        refused(j -> attack(j, "sweep").remove("parryable"));
        refused(j -> attack(j, "sweep").remove("degrees"));
        // Red ground must show where it falls.
        refused(j -> attack(j, "sweep").addProperty("parryable", false));
        refused(j -> attack(j, "sweep").addProperty("from", 5));
        refused(j -> attack(j, "sweep").addProperty("colour", "red"));
        refused(j -> attack(j, "sweep").add("strikes", JsonParser.parseString("[{\"at\": 14, \"parryable\": 1}]")));
        refused(j -> attack(j, "sweep").add("strikes", JsonParser.parseString("[{\"at\": 14, \"shape\": \"line\"}]")));
        refused(j -> attack(j, "whirl").getAsJsonArray("moves").get(0).getAsJsonObject().addProperty("way", "up"));
        refused(j -> attack(j, "whirl").getAsJsonArray("moves").get(0).getAsJsonObject().addProperty("to", 126));
        refused(j -> j.getAsJsonObject("site").remove("call_when"));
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
        assertEquals(List.of(12, 22, 32), plan.attacks().get("triple").attack().strikes());
        assertEquals(Optional.of("triple"), new AttackPicker().pick(plan, 1, 2, 0, n -> n - 1));
    }

    @Test
    void itPicksWhatReachesAndNeverTheSameThreeTimesRunning() {
        BossPlan plan = BossPlan.parse(file());
        Random random = new Random(1);
        AttackPicker picker = new AttackPicker();
        assertEquals(Optional.empty(), picker.pick(plan, 1, 13, 0, random::nextInt));
        assertEquals(Optional.of("throw"), picker.pick(plan, 1, 9, 0, random::nextInt));
        assertEquals(Optional.empty(), picker.pick(plan, 1, 9, 100, random::nextInt), "not again so soon");
        assertEquals(Optional.of("throw"), picker.pick(plan, 1, 9, 180, random::nextInt));
        Set<String> seen = new HashSet<>();
        String last = "";
        int times = 0;
        int now = 1000;
        for (int i = 0; i < 500; i++) {
            String next = picker.pick(plan, 1, 2, now += 50, random::nextInt).orElseThrow();
            times = next.equals(last) ? times + 1 : 1;
            last = next;
            seen.add(next);
            assertFalse(times > 2, "three times " + next);
        }
        assertEquals(Set.of("sweep", "double", "chop", "throw"), seen, "the whirl waits for the second phase");
        assertTrue(Stream.iterate(0, i -> i < 200, i -> i + 1).map(i -> picker.pick(plan, 2, 2, 100000 + i * 50, random::nextInt).orElseThrow()).anyMatch("whirl"::equals));
    }

    /** Decision 0082: some begin only when somebody keeps away. */
    @Test
    void someBeginOnlyFromAfar() {
        BossPlan plan = BossPlan.parse(file("stone_mercenary"));
        AttackPicker picker = new AttackPicker();
        assertEquals(Optional.of("behind"), picker.pick(plan, 1, 8, 0, n -> 0));
        for (int i = 0; i < 100; i++) assertFalse(picker.pick(plan, 1, 1.5, 1000 + i * 200, new Random(i)::nextInt).filter("behind"::equals).isPresent());
    }

    @Test
    void actionsSurviveTheWayToTheClient() {
        Action action = new Action("double", List.of(14, 24), 40);
        assertEquals(action, Action.decode(action.encode()));
        assertEquals(Action.NONE, Action.decode(Action.NONE.encode()));
        Action charge = new Action("charge", List.of(41), 96, 61);
        assertEquals(charge, Action.decode(charge.encode()));
        Action groggy = new Action(Action.GROGGY, List.of(), 80);
        assertEquals(groggy, Action.decode(groggy.encode()));
    }
}
