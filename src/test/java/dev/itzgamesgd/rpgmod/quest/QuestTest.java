package dev.itzgamesgd.rpgmod.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.core.interact.Saying;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfile;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Decision 0036: the quest files point to what exists, in words that exist, and a broken one is refused. */
class QuestTest {
    /** How wide a line may be on the narrowest window the mod is made for, in the pixels of its interface. */
    private static final int BAND = 400;
    private static final Path RESOURCES = Path.of("src/main/resources");

    /** Another feature's part, which adds itself when the mod starts. */
    @BeforeAll
    static void parts() {
        Rules.effect("rpgmod:give_experience", fields -> {
            fields.get("amount");
            return ctx -> { };
        });
        for (String plain : List.of("rpgmod:crack_weapon", "rpgmod:teach_merging")) Rules.effect(plain, fields -> ctx -> { });
        Rules.effect("rpgmod:teach_moves", fields -> {
            fields.optionalText("move");
            return ctx -> { };
        });
        Rules.effect("rpgmod:teach_skill", fields -> {
            fields.text("unlock");
            return ctx -> { };
        });
        Rules.effect("rpgmod:give_rune", fields -> {
            fields.get("rune");
            return ctx -> { };
        });
        Rules.effect("rpgmod:travel", fields -> Trip.parse(null, fields));
        Rules.condition("rpgmod:requests_done", fields -> new Asked("requests", fields.whole("count", 1, 100)));
        Rules.condition("rpgmod:request_taken", fields -> new Asked("taken", 1));
        Rules.condition("rpgmod:waypoint_found", fields -> new Asked("waypoint " + fields.text("waypoint"), 1));
        Rules.condition("rpgmod:enchanted", fields -> new Asked("enchant", 1));
        Rules.condition("rpgmod:weapon_at_least", fields -> new Asked("weapon", 100 * fields.whole("tier", 0, 9) + fields.whole("level", 0, 99)));
    }

    private record Asked(String of, int atLeast) implements Condition {
        @Override
        public boolean test(ServerPlayer player) {
            return false;
        }
    }

    private static JsonElement json(String text) {
        return JsonParser.parseString(text);
    }

    /** A quest of one stage. {@code rest} is what follows its text and target. */
    private static Quest quest(String rest) {
        return Quest.parse(json("{\"category\": \"main\", \"order\": 1, \"name\": \"n\", \"stages\": [{\"text\": \"t\", \"target\": \"p\", " + rest + "}]}"));
    }

    private static void refused(String rest) {
        assertThrows(IllegalArgumentException.class, () -> quest(rest), rest);
    }

    @Test
    void everyStagePointsSomewhereAndIsWrittenInBothLanguages() throws IOException {
        String layout = Files.readString(RESOURCES.resolve("data/rpgmod/worldgen/world_preset/rpg.json"));
        List<Path> files;
        try (Stream<Path> paths = Files.list(RESOURCES.resolve("data/rpgmod/quests"))) {
            files = paths.toList();
        }
        assertFalse(files.isEmpty());
        List<String> keys = new ArrayList<>();
        for (Path file : files) {
            Quest quest = Quest.parse(json(Files.readString(file)));
            keys.add(quest.name());
            quest.giver().ifPresent(giver -> giver.keys().forEach(keys::add));
            for (Quest.Stage stage : quest.stages()) {
                keys.add(stage.text());
                stage.again().ifPresent(keys::add);
                stage.lines().values().forEach(says -> says.forEach(saying -> saying.keys().forEach(keys::add)));
                // Npcs, mobs and materials are checked when the game loads the files.
                switch (stage.target()) {
                    case Quest.Target.Place(String id) -> assertTrue(layout.contains("\"id\": \"" + id + "\""), file + " points to unknown place " + id);
                    case Quest.Target.Trail(String id, int at) -> assertTrue(layout.contains("\"id\": \"" + id + "\""), file + " points to unknown road " + id);
                    case Quest.Target.Dungeon(String id) -> assertTrue(Files.exists(RESOURCES.resolve("data/rpgmod/dungeons/" + id + ".json")), file + " points to unknown dungeon " + id);
                    case Quest.Target.Find(String id) -> {
                        // Or a sight with something to look into, which SightFilesTest reads (decision 0085).
                        if (Files.exists(RESOURCES.resolve("data/rpgmod/sights/" + id + ".json"))) {
                            assertTrue(Files.readString(RESOURCES.resolve("data/rpgmod/sights/" + id + ".json")).contains("\"find\""), id + " has nothing to look into");
                            keys.add("find.rpgmod." + id);
                            break;
                        }
                        Finds.Find find = Finds.Find.parse(json(Files.readString(RESOURCES.resolve("data/rpgmod/finds/" + id + ".json"))));
                        assertTrue(layout.contains("\"id\": \"" + find.place() + "\""), id + " lies in unknown " + find.place());
                        keys.add(find.name());
                    }
                    case Quest.Target.Escort(String id) -> assertTrue(Files.exists(RESOURCES.resolve("data/rpgmod/escorts/" + id + ".json")), file + " points to unknown escort " + id);
                    case Quest.Target.Npc npc -> { }
                }
                stage.traces().ifPresent(from -> assertTrue(layout.contains("\"id\": \"" + from.turns().id() + "\""), file + " has traces beside unknown road " + from.turns().id()));
                for (String field : List.of("place", "region")) {
                    String value = stage.match().get(field);
                    if (value != null) assertTrue(layout.contains("\"" + value + "\""), file + " waits for unknown " + value);
                }
                String mob = stage.match().getOrDefault("mob", "");
                if (mob.startsWith("#rpgmod:")) {
                    assertTrue(Files.exists(RESOURCES.resolve("data/rpgmod/tags/entity_type/" + mob.substring(8) + ".json")), file + " waits for unknown " + mob);
                }
            }
        }
        for (String lang : List.of("ko_kr", "en_us")) {
            JsonObject lines = json(Files.readString(RESOURCES.resolve("assets/rpgmod/lang/" + lang + ".json"))).getAsJsonObject();
            for (String key : keys) assertTrue(lines.has(key), lang + " is missing " + key);
        }
    }

    /** What is said of something that was looked into stands on a band across the window, whose end nobody could read (decision 0091). */
    @Test
    void whatIsFoundIsToldWithinTheBand() throws IOException {
        Set<String> said = new TreeSet<>();
        for (String folder : List.of("quests", "requests")) {
            try (Stream<Path> files = Files.list(RESOURCES.resolve("data/rpgmod/" + folder))) {
                for (Path file : files.toList()) {
                    JsonArray stages = json(Files.readString(file)).getAsJsonObject().getAsJsonArray("stages");
                    for (JsonElement stage : stages == null ? new JsonArray() : stages) {
                        if (stage.getAsJsonObject().get("event").getAsString().equals(Quest.SEARCHED)) {
                            stage.getAsJsonObject().getAsJsonObject("lines").getAsJsonArray("done").forEach(line -> said.add(line.getAsString()));
                        }
                    }
                }
            }
        }
        assertFalse(said.isEmpty());
        for (String lang : List.of("ko_kr", "en_us")) {
            JsonObject lines = json(Files.readString(RESOURCES.resolve("assets/rpgmod/lang/" + lang + ".json"))).getAsJsonObject();
            for (String key : said) {
                int width = lines.get(key).getAsString().codePoints().map(c -> c == ' ' ? 4 : c < 0x250 ? 6 : 9).sum();
                assertTrue(width <= BAND, lang + " " + key + " is " + width + " wide");
            }
        }
    }

    @Test
    void onlyAFightCanBeTriedAgain() {
        refused("\"event\": \"rpgmod:place_entered\", \"match\": {\"place\": \"a\"}, \"again\": \"x\"");
        Quest.Stage stage = quest("\"event\": \"rpgmod:mob_killed\", \"match\": {\"mob\": \"a\"}, \"again\": \"x\", "
                + "\"effects\": [{\"type\": \"rpgmod:unlock\", \"unlock\": \"u\"}]").stages().getFirst();
        assertEquals("x", stage.again().orElseThrow());
        String ride = "\"event\": \"rpgmod:escorted\", \"match\": {\"escort\": \"a\"}, \"again\": \"x\", \"traces\": {\"trail\": \"b\", \"from\": 9, \"at\": 7}";
        assertEquals("x", quest(ride).stages().getFirst().again().orElseThrow());
        assertEquals(new Quest.Traces(new Quest.Target.Trail("b", 9), new Quest.Target.Trail("b", 7)), quest(ride).stages().getFirst().traces().orElseThrow());
        assertEquals(1, stage.effects().size());
    }

    @Test
    void aStageWaitsOnlyForItsOwnEvent() {
        Quest.Stage stage = quest("\"event\": \"rpgmod:place_entered\", \"match\": {\"place\": \"a\"}").stages().getFirst();
        assertTrue(stage.waitsFor("rpgmod:place_entered", "place", "a"));
        assertFalse(stage.waitsFor("rpgmod:place_entered", "place", "b"));
        assertFalse(stage.waitsFor("rpgmod:region_entered", "region", "a"));
        assertEquals(1, stage.count());
    }

    /** Decision 0059. */
    @Test
    void someoneCanSayMoreThanOneThing() {
        String talk = "\"event\": \"rpgmod:talked_to\", \"match\": {\"npc\": \"a\"}, \"lines\": {\"done\": %s}";
        assertEquals(List.of(Saying.of("a")), quest(talk.formatted("\"a\"")).stages().getFirst().lines().get(Quest.DONE));
        assertEquals(List.of(Saying.of("a"), Saying.of("b")), quest(talk.formatted("[\"a\", \"b\"]")).stages().getFirst().lines().get(Quest.DONE));
        for (String broken : List.of("[]", "[1, {}]", "[\"\"]", "{}")) refused(talk.formatted(broken));
        refused("\"event\": \"rpgmod:delivered\", \"match\": {\"npc\": \"a\", \"material\": \"b\"}, \"lines\": {\"ask\": \"a\", \"lacking\": \"b\", \"done\": [\"c\", \"d\"]}");
    }

    /** Decision 0085. */
    @Test
    void whoeverTalksWithSomeoneCanAnswerThem() {
        String talk = "\"event\": \"rpgmod:talked_to\", \"match\": {\"npc\": \"a\"}, \"lines\": {\"done\": %s}";
        String asks = "[{\"text\": \"a\", \"by\": \"c\", \"when\": {\"type\": \"rpgmod:unlocked\", \"unlock\": \"u\"}, \"answers\": [{\"label\": \"yes\", \"says\": \"good\"}, "
                + "{\"label\": \"no\", \"says\": [\"a pity\", \"well\"], \"effects\": [{\"type\": \"rpgmod:unlock\", \"unlock\": \"u\"}]}]}, \"b\"]";
        Saying asked = quest(talk.formatted(asks)).stages().getFirst().lines().get(Quest.DONE).getFirst();
        assertEquals(List.of("yes", "no"), asked.answers().stream().map(Saying.Answer::label).toList());
        assertEquals(1, asked.answers().getLast().effects().size());
        assertTrue(asked.keys().toList().containsAll(List.of("a", "yes", "good", "no", "a pity", "well", "npc.rpgmod.c")));
        // Something is said in any case, and there is something to choose from.
        refused(talk.formatted("[{\"text\": \"a\", \"when\": {\"type\": \"rpgmod:unlocked\", \"unlock\": \"u\"}}]"));
        refused(talk.formatted("[{\"text\": \"a\", \"answers\": [{\"label\": \"yes\", \"says\": \"good\"}]}]"));
        refused(talk.formatted("[{\"text\": \"a\", \"answers\": [{\"label\": \"yes\"}, {\"label\": \"no\"}]}]"));
        // Nobody can be answered in a box, or while they only ask for something.
        refused("\"event\": \"rpgmod:searched\", \"match\": {\"find\": \"a\"}, \"lines\": {\"done\": " + asks + "}");
    }

    @Test
    void targetsAreAPlaceSomeoneOrASpotOnARoad() {
        String one = "{\"category\": \"main\", \"order\": 1, \"name\": \"n\", \"stages\": [{\"text\": \"t\", \"target\": %s, "
                + "\"event\": \"rpgmod:mob_killed\", \"match\": {\"mob\": \"a:b\"}, \"count\": 5}]}";
        assertEquals(new Quest.Target.Npc("a"), Quest.parse(json(one.formatted("{\"npc\": \"a\"}"))).stages().getFirst().target());
        assertEquals(new Quest.Target.Trail("a", 7), Quest.parse(json(one.formatted("{\"trail\": \"a\", \"at\": 7}"))).stages().getFirst().target());
        assertEquals(new Quest.Target.Escort("a"), Quest.parse(json(one.formatted("{\"escort\": \"a\"}"))).stages().getFirst().target());
        for (String broken : List.of("{}", "{\"trail\": \"a\"}", "{\"npc\": \"a\", \"at\": 1}", "null", "[]")) {
            assertThrows(RuntimeException.class, () -> Quest.parse(json(one.formatted(broken))), broken);
        }
    }

    @Test
    void brokenStagesAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> Quest.parse(json("{\"category\": \"main\", \"order\": 1, \"name\": \"n\", \"stages\": []}")));
        refused("\"event\": \"rpgmod:danced\", \"match\": {\"npc\": \"a\"}");
        refused("\"event\": \"rpgmod:place_entered\", \"match\": {\"region\": \"a\"}");
        refused("\"event\": \"rpgmod:place_entered\", \"match\": {\"place\": \"a\"}, \"count\": 2");
        refused("\"event\": \"rpgmod:mob_killed\", \"match\": {\"mob\": \"a:b\"}, \"count\": 0");
        refused("\"event\": \"rpgmod:mob_killed\", \"match\": {\"mob\": \"a:b\"}, \"cuont\": 3");
        refused("\"event\": \"rpgmod:talked_to\", \"match\": {\"npc\": \"a\"}");
        refused("\"event\": \"rpgmod:condition\", \"lines\": {\"ask\": \"a\"}");
        refused("\"event\": \"rpgmod:place_entered\", \"match\": {\"place\": \"a\"}, \"when\": {\"type\": \"rpgmod:unlocked\", \"unlock\": \"u\"}");
        refused("\"event\": \"rpgmod:delivered\", \"match\": {\"npc\": \"a\", \"material\": \"b\"}, \"lines\": {\"ask\": \"a\", \"done\": \"b\"}");
    }

    /** Decision 0068. */
    @Test
    void onlyATalkBeginsByItselfAndOnlySomeoneSaysThings() {
        assertTrue(quest("\"event\": \"rpgmod:talked_to\", \"match\": {\"npc\": \"a\"}, \"lines\": {\"done\": \"b\"}, \"speaks_first\": true").stages().getFirst().speaksFirst());
        refused("\"event\": \"rpgmod:mob_killed\", \"match\": {\"mob\": \"a:b\"}, \"speaks_first\": true");
        String when = "\"event\": \"rpgmod:condition\", \"when\": {\"type\": \"rpgmod:request_taken\"}";
        assertTrue(quest(when).stages().getFirst().lines().isEmpty(), "nobody is at a place to ask for it");
        refused(when + ", \"lines\": {\"ask\": \"a\"}");
        String box = "\"event\": \"rpgmod:searched\", \"match\": {\"find\": \"a\"}, \"lines\": {\"done\": %s}";
        assertEquals(2, quest(box.formatted("[\"a\", \"b\"]")).stages().getFirst().said(Quest.DONE).size());
        refused(box.formatted("[\"a\", \"b\", \"c\"]"));
    }

    /** What the smith says it takes is what it takes, and the first request pays for it (decision 0068). */
    @Test
    void theSmithKnowsHisPrices() throws IOException {
        JsonObject track = json(Files.readString(RESOURCES.resolve("data/rpgmod/smithing/swordsman.json"))).getAsJsonObject();
        int gold = 0;
        int scrap = 0;
        for (int step = 1; step < 3; step++) {
            JsonObject cost = track.getAsJsonArray("tiers").get(0).getAsJsonObject().getAsJsonArray("steps").get(step).getAsJsonObject();
            gold += cost.getAsJsonObject("money").get("gold").getAsInt();
            scrap += cost.getAsJsonObject("materials").get("iron_scrap").getAsInt();
        }
        assertEquals(45, scrap, "he says forty-five");
        JsonObject lines = json(Files.readString(RESOURCES.resolve("assets/rpgmod/lang/ko_kr.json"))).getAsJsonObject();
        assertTrue(lines.get("quest.rpgmod.guild_start.money.done.1").getAsString().contains("마흔다섯 개와 " + gold + "골드"), "he says " + gold);
        // The money has to run short, or there would be no reason to go to the guild (decision 0069).
        int paid = 0;
        for (String quest : List.of("first_road", "guild_start")) {
            JsonObject file = json(Files.readString(RESOURCES.resolve("data/rpgmod/quests/" + quest + ".json"))).getAsJsonObject();
            for (JsonElement stage : file.getAsJsonArray("stages")) {
                if (stage.getAsJsonObject().has("effects")) paid += gold(stage.getAsJsonObject().getAsJsonArray("effects"));
            }
            if (quest.equals("first_road")) paid += gold(file.getAsJsonArray("rewards"));
        }
        assertEquals(100, paid, "what the story pays before the first request");
        try (Stream<Path> requests = Files.list(RESOURCES.resolve("data/rpgmod/requests"))) {
            for (Path file : requests.toList()) {
                for (JsonElement reward : json(Files.readString(file)).getAsJsonObject().getAsJsonArray("rewards")) {
                    if (!reward.getAsJsonObject().get("type").getAsString().equals("rpgmod:give_money") || reward.getAsJsonObject().has("currency")) continue;
                    // 50 are left of what the way there paid.
                    assertTrue(reward.getAsJsonObject().get("amount").getAsInt() + 50 >= gold, file + " is not enough for +3");
                }
            }
        }
    }

    private static int gold(Iterable<JsonElement> effects) {
        int gold = 0;
        for (JsonElement effect : effects) {
            if (effect.getAsJsonObject().get("type").getAsString().equals("rpgmod:give_money")) gold += effect.getAsJsonObject().get("amount").getAsInt();
        }
        return gold;
    }

    /** Decision 0105: a beaten boss does not come back, so no request sends anyone after one. */
    @Test
    void noRequestSendsForABoss() throws IOException {
        Set<String> bosses = new TreeSet<>();
        try (Stream<Path> files = Files.list(RESOURCES.resolve("data/rpgmod/bosses"))) {
            files.forEach(file -> bosses.add("rpgmod:" + file.getFileName().toString().replace(".json", "")));
        }
        assertTrue(bosses.contains("rpgmod:bandit_chief"));
        try (Stream<Path> requests = Files.list(RESOURCES.resolve("data/rpgmod/requests"))) {
            for (Path file : requests.toList()) {
                JsonObject goal = json(Files.readString(file)).getAsJsonObject().getAsJsonObject("goal");
                JsonObject match = goal == null ? null : goal.getAsJsonObject("match");
                if (match == null || !match.has("mob")) continue;
                assertFalse(bosses.contains(match.get("mob").getAsString()), file + " sends for a boss");
            }
        }
    }

    /** Decisions 0043 and 0056: he is not to be met with a sword that was hardly upgraded. */
    @Test
    void theSmithComesBeforeTheChief() throws IOException {
        Quest before = Quest.parse(json(Files.readString(RESOURCES.resolve("data/rpgmod/quests/guild_start.json"))));
        Quest chief = Quest.parse(json(Files.readString(RESOURCES.resolve("data/rpgmod/quests/bandit_chief.json"))));
        assertTrue(before.order() < chief.order());
        assertEquals(new Asked("weapon", 3), before.stages().getLast().when().orElseThrow());
        assertEquals(new Quest.Target.Npc("royal_smith"), before.stages().getLast().target());
    }

    @Test
    void aQuestWithAGiverWaitsUntilAccepted() {
        Quest first = Quest.parse(json("""
                {"category": "main", "name": "q.first", "order": 1,
                 "stages": [{"text": "s.1", "target": {"npc": "a"}, "event": "rpgmod:talked_to", "match": {"npc": "a"}, "lines": {"done": "d"}}],
                 "rewards": [{"type": "rpgmod:give_money", "amount": 1}]}"""));
        Quest next = Quest.parse(json("""
                {"category": "main", "name": "q.next", "order": 2,
                 "giver": {"npc": "b", "hint": "h", "lines": ["ask"], "offer": "o", "done": "d"},
                 "stages": [{"text": "s.2", "target": {"npc": "c"}, "event": "rpgmod:talked_to", "match": {"npc": "c"}, "lines": {"done": "d2"}}],
                 "rewards": [{"type": "rpgmod:give_money", "amount": 1}]}"""));
        Identifier firstId = Identifier.fromNamespaceAndPath("rpgmod", "first");
        Identifier nextId = Identifier.fromNamespaceAndPath("rpgmod", "next");
        Map<Identifier, Quest> quests = Map.of(firstId, first, nextId, next);
        Progress done = new Progress(1, 0, true, false, false);

        // Without a giver, the first quest begins by itself. New saves carry the 0112 marker from the start.
        PlayerProfile fresh = PlayerProfile.EMPTY.withSection(Progress.GIVERS, true);
        assertEquals(firstId, Quests.current(quests, fresh).orElseThrow().quest());
        assertTrue(Quests.waiting(quests, fresh).isEmpty());

        // Once the first finishes, the second waits for its giver instead of starting on its own.
        PlayerProfile afterFirst = fresh.withSection(Progress.SECTION, Map.of(firstId.getPath(), done));
        assertTrue(Quests.current(quests, afterFirst).isEmpty());
        assertEquals(nextId, Quests.waiting(quests, afterFirst).orElseThrow().quest());

        // Accepting moves it from waiting to current.
        PlayerProfile accepted = afterFirst.withSection(Progress.SECTION, Map.of(
                firstId.getPath(), done,
                nextId.getPath(), new Progress(0, 0, false, false, true)));
        assertEquals(nextId, Quests.current(quests, accepted).orElseThrow().quest());
        assertTrue(Quests.waiting(quests, accepted).isEmpty());

        // Saves that already entered or tried a stage also continue with a giver.
        for (Progress started : List.of(
                new Progress(1, 0, false, false, false),
                new Progress(0, 1, false, false, false),
                new Progress(0, 0, false, true, false))) {
            PlayerProfile progressed = afterFirst.withSection(Progress.SECTION, Map.of(
                    firstId.getPath(), done,
                    nextId.getPath(), started));
            assertEquals(nextId, Quests.current(quests, progressed).orElseThrow().quest(), "started for " + started);
            assertTrue(Quests.waiting(quests, progressed).isEmpty(), "not waiting for " + started);
        }
    }

    @Test
    void anOldSaveWithoutMarkerContinuesAtStageZeroWithoutAccepting() {
        Quest first = Quest.parse(json("""
                {"category": "main", "name": "q.first", "order": 1,
                 "stages": [{"text": "s.1", "target": {"npc": "a"}, "event": "rpgmod:talked_to", "match": {"npc": "a"}, "lines": {"done": "d"}}],
                 "rewards": [{"type": "rpgmod:give_money", "amount": 1}]}"""));
        Quest next = Quest.parse(json("""
                {"category": "main", "name": "q.next", "order": 2,
                 "giver": {"npc": "b", "hint": "h", "lines": ["ask"], "offer": "o", "done": "d"},
                 "stages": [{"text": "s.2", "target": {"npc": "c"}, "event": "rpgmod:talked_to", "match": {"npc": "c"}, "lines": {"done": "d2"}}],
                 "rewards": [{"type": "rpgmod:give_money", "amount": 1}]}"""));
        Quest third = Quest.parse(json("""
                {"category": "main", "name": "q.third", "order": 3,
                 "giver": {"npc": "d", "hint": "h3", "lines": ["ask3"], "offer": "o3", "done": "d3"},
                 "stages": [{"text": "s.3", "target": {"npc": "e"}, "event": "rpgmod:talked_to", "match": {"npc": "e"}, "lines": {"done": "d4"}}],
                 "rewards": [{"type": "rpgmod:give_money", "amount": 1}]}"""));
        Identifier firstId = Identifier.fromNamespaceAndPath("rpgmod", "first");
        Identifier nextId = Identifier.fromNamespaceAndPath("rpgmod", "next");
        Identifier thirdId = Identifier.fromNamespaceAndPath("rpgmod", "third");
        Map<Identifier, Quest> quests = Map.of(firstId, first, nextId, next, thirdId, third);
        Progress done = new Progress(1, 0, true, false, false);

        // Brand-new empty profile gets only the marker without pre-accepting quests.
        PlayerProfile newMarked = Quests.migrate(quests, PlayerProfile.EMPTY);
        assertTrue(newMarked.section(Progress.GIVERS));
        assertTrue(newMarked.section(Progress.SECTION).isEmpty());

        // Old saves (no GIVERS marker, previous quest finished, next quest at stage 0, count 0) continue without accepting.
        for (Map<String, Progress> raw : List.of(
                Map.of(firstId.getPath(), done),
                Map.of(firstId.getPath(), done, nextId.getPath(), new Progress(0, 0, false, false, false)))) {
            PlayerProfile oldSave = PlayerProfile.EMPTY.withSection(Progress.SECTION, raw);
            assertFalse(oldSave.section(Progress.GIVERS));
            assertEquals(nextId, Quests.current(quests, oldSave).orElseThrow().quest());
            assertTrue(Quests.waiting(quests, oldSave).isEmpty());

            PlayerProfile migrated = Quests.migrate(quests, oldSave);
            assertTrue(migrated.section(Progress.GIVERS));
            assertTrue(migrated.section(Progress.SECTION).get(nextId.getPath()).accepted());
            assertEquals(nextId, Quests.current(quests, migrated).orElseThrow().quest());

            // Once that migrated quest finishes, the following quest waits at its giver as usual.
            PlayerProfile afterNext = migrated.withSection(Progress.SECTION, Map.of(
                    firstId.getPath(), done,
                    nextId.getPath(), done));
            assertTrue(Quests.current(quests, afterNext).isEmpty());
            assertEquals(thirdId, Quests.waiting(quests, afterNext).orElseThrow().quest());
        }
    }

    @Test
    void giverValidationRefusesMissingFieldsAndSupportsFirstStage() {
        String usesFirstStage = """
                {"category": "main", "name": "q.two", "order": 2,
                 "giver": {"npc": "b", "hint": "h", "offer": "o"},
                 "stages": [{"text": "s.0", "target": {"npc": "b"}, "event": "rpgmod:talked_to", "match": {"npc": "b"}, "lines": {"done": "d"}}],
                 "rewards": [{"type": "rpgmod:give_money", "amount": 1}]}""";
        Quest parsed = Quest.parse(json(usesFirstStage));
        assertTrue(parsed.giver().orElseThrow().usesFirstStage());

        for (String broken : new String[] {
                usesFirstStage.replace("\"offer\": \"o\"", "\"offer\": \"\""),
                usesFirstStage.replace("\"hint\": \"h\", ", ""),
                usesFirstStage.replace("\"offer\": \"o\"", "\"lines\": [\"a\"], \"offer\": \"o\""),
                usesFirstStage.replace("\"npc\": \"b\", \"hint\"", "\"npc\": \"other\", \"hint\"")
        }) {
            assertThrows(IllegalArgumentException.class, () -> Quest.parse(json(broken)), broken);
        }
    }
}
