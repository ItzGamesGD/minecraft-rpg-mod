package dev.itzgamesgd.rpgmod.npc;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.itzgamesgd.rpgmod.PlaceBlocks;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Decision 0081: at every stage of the story, whatever shows it has room among the houses, the people and everything else that is there then. */
class SightFilesTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path DATA = RESOURCES.resolve("data/rpgmod");
    /** How near two people may stand to each other. */
    private static final double APART = 0.8;
    /** Half as wide as someone, a little less so that one may lean on something. */
    private static final double BODY = 0.25;

    private static JsonObject read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    private static Map<String, JsonObject> all(String folder) throws IOException {
        Map<String, JsonObject> found = new TreeMap<>();
        try (Stream<Path> files = Files.list(DATA.resolve(folder))) {
            for (Path file : files.toList()) found.put(file.getFileName().toString().replace(".json", ""), read(file));
        }
        return found;
    }

    /** The files without their conditions, which belong to features that are not running here. */
    static Map<String, Sight> sights() throws IOException {
        Map<String, Sight> found = new TreeMap<>();
        for (Map.Entry<String, JsonObject> file : all("sights").entrySet()) found.put(file.getKey(), Sight.parse(TownsfolkFilesTest.withoutConditions(file.getValue())));
        return found;
    }

    // ---- the story, as far as conditions need it

    /** What somebody asks for besides the story (decision 0085). @param ends what the answers given in it may have unlocked in the end */
    private record Favor(JsonObject when, List<String> stages, List<Set<String>> ends) {
        static Favor read(JsonObject file) {
            List<String> stages = new ArrayList<>();
            for (JsonElement stage : file.getAsJsonArray("stages")) stages.add(last(stage));
            List<Set<String>> ends = new ArrayList<>(List.of(Set.of()));
            questions(file.get("stages"), ends);
            return new Favor(file.getAsJsonObject("when"), stages, ends);
        }

        private static void questions(JsonElement in, List<Set<String>> ends) {
            if (in.isJsonArray()) in.getAsJsonArray().forEach(one -> questions(one, ends));
            if (!in.isJsonObject()) return;
            in.getAsJsonObject().entrySet().forEach(one -> questions(one.getValue(), ends));
            if (!in.getAsJsonObject().has("answers")) return;
            List<Set<String>> answered = new ArrayList<>();
            for (Set<String> end : ends) for (JsonElement answer : in.getAsJsonObject().getAsJsonArray("answers")) {
                Set<String> with = new TreeSet<>(end);
                if (answer.getAsJsonObject().has("effects")) for (JsonElement effect : answer.getAsJsonObject().getAsJsonArray("effects")) {
                    if (effect.getAsJsonObject().has("unlock")) with.add(effect.getAsJsonObject().get("unlock").getAsString());
                }
                if (!answered.contains(with)) answered.add(with);
            }
            ends.clear();
            ends.addAll(answered);
        }

        /** Whether anything that is written there may ask how it stands with this. */
        boolean named(String name, String text) {
            return Stream.concat(Stream.of(name), ends.stream().flatMap(Set::stream)).anyMatch(word -> text.contains("\"" + word + "\""));
        }
    }

    private static String last(JsonElement stage) {
        String text = stage.getAsJsonObject().get("text").getAsString();
        return text.substring(text.lastIndexOf('.') + 1);
    }

    /**
     * One moment of the game.
     *
     * @param now      the stage of the story; after the last one it is over
     * @param taken    the favor the player is at, or an empty name, and its {@code step}
     * @param over     the favors that are done
     * @param unlocked what was unlocked in them
     */
    private record Moment(int now, String taken, String step, Set<String> over, Set<String> unlocked) {
        private Moment taking(String favor, String stage) {
            return new Moment(now, favor, stage, over, unlocked);
        }

        private Moment done(String favor, Set<String> end) {
            return new Moment(now, taken, step, with(over, Set.of(favor)), with(unlocked, end));
        }

        private static Set<String> with(Set<String> some, Set<String> more) {
            Set<String> all = new TreeSet<>(some);
            all.addAll(more);
            return all;
        }
    }

    /** @param scenes which scene is on at each stage, or an empty name */
    private record Story(List<String> stages, List<String> scenes, Map<String, Integer> unlocks, Map<String, Integer> ends, Map<String, Favor> favors) {
        static Story read() throws IOException {
            List<String> stages = new ArrayList<>(), scenes = new ArrayList<>();
            Map<String, Integer> unlocks = new TreeMap<>(), ends = new TreeMap<>();
            List<Map.Entry<String, JsonObject>> quests = all("quests").entrySet().stream().filter(quest -> quest.getValue().get("category").getAsString().equals("main"))
                    .sorted(Comparator.comparingInt(quest -> quest.getValue().get("order").getAsInt())).toList();
            for (Map.Entry<String, JsonObject> quest : quests) {
                for (JsonElement one : quest.getValue().getAsJsonArray("stages")) {
                    stages.add(quest.getKey() + "." + last(one));
                    scenes.add(one.getAsJsonObject().has("scene") ? one.getAsJsonObject().get("scene").getAsString() : "");
                    // A stage that waits for an unlock is over with it.
                    if (one.getAsJsonObject().has("when") && one.getAsJsonObject().getAsJsonObject("when").has("unlock")) {
                        unlocks.put(one.getAsJsonObject().getAsJsonObject("when").get("unlock").getAsString(), stages.size());
                    }
                    if (one.getAsJsonObject().has("effects")) for (JsonElement effect : one.getAsJsonObject().getAsJsonArray("effects")) {
                        if (effect.getAsJsonObject().has("unlock")) unlocks.put(effect.getAsJsonObject().get("unlock").getAsString(), stages.size());
                    }
                }
                ends.put(quest.getKey(), stages.size());
            }
            Map<String, Favor> favors = new TreeMap<>();
            all("requests").forEach((name, request) -> {
                if (request.has("asks")) favors.put(name, Favor.read(request));
            });
            return new Story(stages, scenes, unlocks, ends, favors);
        }

        /** Every way it can stand with these favors at that stage of the story: any of them done, and no more than one of them just being done. */
        List<Moment> moments(int now, Set<String> some) {
            List<Moment> moments = new ArrayList<>(List.of(new Moment(now, "", "", Set.of(), Set.of())));
            for (String name : some) {
                Favor favor = favors.get(name);
                // Whoever took it goes on with it even when nobody else could take it any more.
                if (IntStream.rangeClosed(0, now).noneMatch(at -> fits(favor.when, new Moment(at, "", "", Set.of(), Set.of())))) continue;
                for (Moment before : List.copyOf(moments)) {
                    for (Set<String> end : favor.ends) moments.add(before.done(name, end));
                    if (before.taken.isEmpty()) for (String stage : favor.stages) moments.add(before.taking(name, stage));
                }
            }
            return moments;
        }

        private int at(String stage) {
            int at = stages.indexOf(stage);
            assertTrue(at >= 0, "no stage " + stage);
            return at;
        }

        /** Whether a condition holds at that moment. */
        boolean holds(JsonObject one, Moment at) {
            JsonElement when = one.get("when");
            return when == null || fits(when.getAsJsonObject(), at);
        }

        private boolean fits(JsonObject when, Moment moment) {
            int now = moment.now;
            return switch (when.get("type").getAsString()) {
                case "rpgmod:story" -> (!when.has("from") || now >= at(when.get("from").getAsString())) && (!when.has("until") || now < at(when.get("until").getAsString()));
                case "rpgmod:quest_finished" -> now >= ends.get(when.get("quest").getAsString());
                case "rpgmod:unlocked" -> {
                    String unlock = when.get("unlock").getAsString();
                    assertTrue(unlocks.containsKey(unlock) || favors.values().stream().anyMatch(favor -> favor.ends.stream().anyMatch(end -> end.contains(unlock))), "nothing unlocks " + unlock);
                    yield unlocks.containsKey(unlock) ? now >= unlocks.get(unlock) : moment.unlocked.contains(unlock);
                }
                case "rpgmod:request_at" -> {
                    Favor favor = favor(when);
                    String stage = when.has("stage") ? when.get("stage").getAsString() : favor.stages.getFirst();
                    assertTrue(favor.stages.contains(stage), "no stage " + when);
                    yield moment.taken.equals(when.get("request").getAsString()) && (!when.has("stage") || moment.step.equals(stage));
                }
                case "rpgmod:favor_done" -> favor(when) != null && moment.over.contains(when.get("request").getAsString());
                case "rpgmod:favor_open" -> !moment.over.contains(when.get("request").getAsString()) && !moment.taken.equals(when.get("request").getAsString()) && fits(favor(when).when, moment);
                case "rpgmod:not" -> !fits(when.getAsJsonObject("condition"), moment);
                case "rpgmod:all_of" -> when.getAsJsonArray("conditions").asList().stream().allMatch(each -> fits(each.getAsJsonObject(), moment));
                case "rpgmod:any_of" -> when.getAsJsonArray("conditions").asList().stream().anyMatch(each -> fits(each.getAsJsonObject(), moment));
                default -> throw new AssertionError("unknown condition " + when);
            };
        }

        private Favor favor(JsonObject when) {
            String name = when.get("request").getAsString();
            assertTrue(favors.containsKey(name), "no favor " + name);
            return favors.get(name);
        }
    }

    // ---- what is there

    /** In the plan, where a column's middle is half a block from its corner. */
    private record Body(String who, Vec3 at) {
    }

    /** @param of whose wall it is, so that what belongs together may touch */
    private record Wall(String of, Vec3 at, double half) {
        double from(Vec3 there) {
            return Math.max(Math.max(Math.abs(there.x - at.x), Math.abs(there.z - at.z)) - half, 0);
        }

        boolean cuts(Wall other) {
            return Math.abs(at.x - other.at.x) < half + other.half - 0.15 && Math.abs(at.z - other.at.z) < half + other.half - 0.15;
        }
    }

    private static Vec3 plan(double x, double z) {
        return new Vec3(x + 0.5, 0, z + 0.5);
    }

    private static Vec3 plan(Act.Spot spot) {
        return plan(spot.x(), spot.z());
    }

    private static List<Wall> walls(String of, Sight.Thing thing) throws IOException {
        if (thing.horse().isPresent()) return List.of(new Wall(of, plan(thing.at()), 0.7));
        if (thing.prop().isEmpty()) return List.of();
        Prop prop = Prop.parse(read(DATA.resolve("props/" + thing.prop().get().getPath() + ".json")));
        return prop.solid().stream().map(box -> new Wall(of, plan(thing.at()).add(box.at().yRot((float) Math.toRadians(-thing.yaw()))), box.wide() / 2)).toList();
    }

    /** Where someone goes, from their own spot on. */
    private static List<Vec3> way(Sight.Person person, List<Act> acts) {
        List<Vec3> way = new ArrayList<>(List.of(plan(person.at())));
        for (Act act : acts) if (act instanceof Act.Go(Act.Spot to, double speed)) way.add(plan(to));
        return way;
    }

    /** All day long, and when they meet the player. */
    private static List<List<Vec3>> ways(Sight.Person person) {
        return List.of(way(person, person.does()), way(person, person.meets().map(Sight.Meeting::does).orElse(List.of())));
    }

    private static List<Vec3> between(Vec3 from, Vec3 to) {
        int steps = (int) (from.distanceTo(to) * 4) + 1;
        return Stream.iterate(0, i -> i <= steps, i -> i + 1).map(i -> from.lerp(to, (double) i / steps)).toList();
    }

    @Test
    void everythingHasRoomAtEveryStage() throws IOException {
        Story story = Story.read();
        Map<String, JsonObject> raw = all("sights");
        Map<String, Sight> sights = sights();
        Map<String, JsonObject> npcs = all("npcs");
        Map<String, Scene> scenes = SceneFilesTest.scenes();
        Map<String, Defence> defences = DefenceFilesTest.defences();
        TreeSet<String> wrong = new TreeSet<>();
        for (String place : sights.values().stream().flatMap(sight -> sight.where().built().stream()).distinct().toList()) {
            List<String> here = sights.entrySet().stream().filter(file -> file.getValue().where().built().equals(Optional.of(place))).map(Map.Entry::getKey).toList();
            // Of any other favor there is nothing here.
            String written = here.stream().map(file -> raw.get(file).toString()).reduce("", String::concat);
            Set<String> favors = new TreeSet<>(story.favors.keySet());
            favors.removeIf(favor -> !story.favors.get(favor).named(favor, written));
            Set<List<String>> known = new HashSet<>();
            Map<String, List<Wall>> solid = new HashMap<>();
            for (String file : here) for (int i = 0; i < sights.get(file).things().size(); i++) {
                Sight.Thing thing = sights.get(file).things().get(i);
                solid.put(file + " " + i, walls(file + " " + thing.at(), thing));
            }
            List<Body> always = new ArrayList<>();
            List<List<Vec3>> lanes = new ArrayList<>();
            for (Map.Entry<String, JsonObject> town : all("townsfolk").entrySet()) {
                Town folk = Town.parse(TownsfolkFilesTest.withoutConditions(town.getValue()));
                if (!folk.place().equals(place)) continue;
                folk.people().forEach((name, person) -> {
                    List<Vec3> way = person.walk().stream().map(spot -> plan(spot.x(), spot.z())).toList();
                    if (person.walks()) lanes.add(way);
                    else always.add(new Body(name, way.getFirst()));
                });
            }
            for (int now = 0; now <= story.stages.size(); now++) for (Moment moment : story.moments(now, favors)) {
                List<Body> bodies = new ArrayList<>(always);
                List<Wall> walls = new ArrayList<>();
                Map<String, List<List<Vec3>>> ways = new TreeMap<>();
                for (Map.Entry<String, JsonObject> npc : npcs.entrySet()) {
                    JsonObject one = npc.getValue();
                    if (one.get("place").getAsString().equals(place) && story.holds(one, moment)) {
                        bodies.add(new Body(npc.getKey(), plan(one.getAsJsonArray("offset").get(0).getAsInt(), one.getAsJsonArray("offset").get(1).getAsInt())));
                    }
                }
                // Whoever defends the village is there as long as its quest is.
                if (place.equals("forest_village") && now >= story.at("village_nights.ask") && now < story.at("merchant_road.ask")) {
                    defences.get("forest_village").people().forEach((name, person) -> bodies.add(new Body(name, plan(person.post().at().x(), person.post().at().z()))));
                }
                // Whoever the story has go there and stay.
                String scene = now < story.scenes.size() ? story.scenes.get(now) : "";
                if (!scene.isEmpty() && scenes.get(scene).move() instanceof Scene.Move.Go go && go.place().equals(place)) bodies.add(new Body(scene, plan(go.at().x(), go.at().z())));
                List<String> there = new ArrayList<>(bodies.stream().map(Body::who).toList());
                for (String file : here) {
                    Sight sight = sights.get(file);
                    if (!story.holds(raw.get(file), moment)) continue;
                    for (int i = 0; i < sight.things().size(); i++) {
                        if (!story.holds(raw.get(file).getAsJsonArray("things").get(i).getAsJsonObject(), moment)) continue;
                        there.add(file + " " + i);
                        walls.addAll(solid.get(file + " " + i));
                    }
                    for (Map.Entry<String, Sight.Person> person : sight.people().entrySet()) {
                        if (!story.holds(raw.get(file).getAsJsonObject("people").getAsJsonObject(person.getKey()), moment)) continue;
                        there.add(file + " " + person.getKey());
                        bodies.add(new Body(file + " " + person.getKey(), plan(person.getValue().at())));
                        ways.put(file + " " + person.getKey(), ways(person.getValue()));
                    }
                }
                // Nothing has changed here since it was looked at.
                if (!known.add(there)) continue;
                String stage = (now < story.stages.size() ? story.stages.get(now) : "the end") + (moment.taken.isEmpty() ? "" : " and " + moment.taken + "." + moment.step);
                for (int i = 0; i < bodies.size(); i++) for (int j = i + 1; j < bodies.size(); j++) {
                    if (bodies.get(i).at.distanceTo(bodies.get(j).at) < APART) wrong.add(bodies.get(i).who + " stands in " + bodies.get(j).who + " from " + first(wrong, bodies.get(i).who + " stands in " + bodies.get(j).who, stage));
                }
                for (Wall wall : walls) {
                    for (Body body : bodies) if (wall.from(body.at) < BODY && !sits(sights, body.who)) wrong.add(body.who + " stands in what " + wall.of + " is");
                    for (List<Vec3> lane : lanes) for (int i = 1; i < lane.size(); i++) {
                        if (between(lane.get(i - 1), lane.get(i)).stream().anyMatch(at -> wall.from(at) < BODY)) wrong.add("someone walks through what " + wall.of + " is, near " + lane.get(i));
                    }
                    ways.forEach((who, both) -> both.forEach(way -> {
                        for (int i = 1; i < way.size(); i++) if (between(way.get(i - 1), way.get(i)).stream().anyMatch(at -> wall.from(at) < BODY)) wrong.add(who + " walks through what " + wall.of + " is on the way to " + way.get(i));
                    }));
                    for (Wall other : walls) if (wall.of.compareTo(other.of) < 0 && wall.cuts(other)) wrong.add(wall.of + " is in " + other.of);
                }
            }
        }
        assertTrue(wrong.isEmpty(), String.join("\n", wrong));
    }

    /** The same trouble only once, with the first stage it shows up at. */
    private static String first(TreeSet<String> known, String trouble, String stage) {
        return known.stream().filter(one -> one.startsWith(trouble + " from ")).map(one -> one.substring(trouble.length() + 6)).findFirst().orElse(stage);
    }

    private static boolean sits(Map<String, Sight> sights, String who) {
        String[] name = who.split(" ");
        Sight sight = sights.get(name[0]);
        return sight != null && sight.people().containsKey(name[1]) && (sight.people().get(name[1]).sits() || sight.people().get(name[1]).pose() == Act.Pose.LIES);
    }

    @Test
    void nothingStandsInAHouse() throws IOException {
        TreeSet<String> wrong = new TreeSet<>();
        for (Map.Entry<String, Sight> file : sights().entrySet()) {
            Sight sight = file.getValue();
            if (sight.where().built().isEmpty()) continue;
            Map<Vec3, String> blocks = PlaceBlocks.of(sight.where().built().get());
            int street = sight.where().ground().map(ground -> street(blocks, plan(ground))).orElse(1);
            double edge = blocks.keySet().stream().mapToDouble(at -> Math.abs(at.z)).max().orElseThrow() - 1;
            for (Sight.Thing thing : sight.things()) for (Wall wall : walls(file.getKey() + " " + thing.at(), thing)) {
                double inside = wall.half - 0.1;
                for (double x = -inside; x <= inside + 0.01; x += inside / 4) for (double z = -inside; z <= inside + 0.01; z += inside / 4) {
                    Vec3 at = wall.at.add(x, 0, z);
                    int ground = street(blocks, at);
                    if (ground != street) wrong.add(wall.of + " is on ground of height " + ground + " and not " + street + " at column " + (int) Math.floor(at.x) + " " + (int) Math.floor(at.z));
                }
            }
            sight.people().forEach((name, person) -> {
                assertTrue(Files.exists(RESOURCES.resolve("assets/rpgmod/textures/entity/npc/" + person.skin() + ".png")), file.getKey() + " " + name + " has no skin " + person.skin());
                for (Vec3 at : ways(person).stream().flatMap(List::stream).toList()) {
                    // Outside there is a road, which differs from world to world.
                    if (Math.abs(at.z) > edge) continue;
                    for (double x : new double[] {-0.3, 0.3}) for (double z : new double[] {-0.3, 0.3}) {
                        int ground = street(blocks, at.add(x, 0, z));
                        if (ground != street) wrong.add(file.getKey() + " " + name + " is on ground of height " + ground + " and not " + street + " at " + at);
                    }
                }
            });
        }
        assertTrue(wrong.isEmpty(), String.join("\n", wrong));
    }

    /** The lowest one can stand on there. */
    private static int street(Map<Vec3, String> blocks, Vec3 at) {
        for (int y = -3; y < 24; y++) {
            if (!TownsfolkFilesTest.soft(block(blocks, at, y)) && TownsfolkFilesTest.soft(block(blocks, at, y + 1)) && TownsfolkFilesTest.soft(block(blocks, at, y + 2))) return y + 1;
        }
        return 99;
    }

    private static String block(Map<Vec3, String> blocks, Vec3 at, int y) {
        return blocks.getOrDefault(new Vec3(Math.floor(at.x), y, Math.floor(at.z)), "minecraft:air");
    }

    @Test
    void whatIsNamedAndWrittenIsInBothLanguages() throws IOException {
        TreeSet<String> words = new TreeSet<>();
        for (Sight sight : sights().values()) {
            sight.things().stream().flatMap(thing -> Stream.of(thing.text().stream(), thing.find().map(Sight.Find::text).stream(), thing.find().flatMap(Sight.Find::note).stream()).flatMap(s -> s)).forEach(words::add);
            sight.people().values().stream().flatMap(person -> Stream.concat(person.name().stream(), person.who().stream())).forEach(words::add);
            sight.carts().values().stream().flatMap(cart -> cart.who().stream()).forEach(words::add);
            for (Sight.Traveller cart : sight.carts().values()) {
                assertTrue(Files.exists(RESOURCES.resolve("assets/rpgmod/textures/entity/npc/" + cart.skin() + ".png")), "no skin " + cart.skin());
            }
        }
        for (String lang : List.of("ko_kr", "en_us")) {
            JsonObject known = read(RESOURCES.resolve("assets/rpgmod/lang/" + lang + ".json"));
            for (String key : words) assertTrue(known.has(key), lang + " is missing " + key);
            assertEquals(new TreeSet<>(words.stream().filter(key -> key.startsWith("sight.")).toList()), new TreeSet<>(known.keySet().stream().filter(key -> key.startsWith("sight.")).toList()));
        }
    }

    /** Whoever is seen at one spot of the story is seen there until it goes on, not only at some of its stages. */
    @Test
    void everyPropIsUsed() throws IOException {
        TreeSet<String> used = new TreeSet<>(EscortFilesTest.escorts().values().stream().flatMap(escort -> Stream.concat(escort.cart().stream(), escort.last().stream())).map(id -> id.getPath()).toList());
        // Rolled into the way of the carts, see Escorts.
        used.add("fallen_trunk");
        for (Sight sight : sights().values()) {
            sight.things().stream().flatMap(thing -> thing.prop().stream()).forEach(prop -> used.add(prop.getPath()));
            sight.carts().values().stream().flatMap(cart -> cart.props().stream()).forEach(prop -> used.add(prop.getPath()));
        }
        assertEquals(used, all("props").keySet());
    }

    @Test
    void aSightIsWhole() {
        String person = "{\"at\": [0, 0], \"skin\": \"s\"%s}";
        String sight = "{\"place\": \"p\", \"people\": {\"a\": %s}}";
        assertDoesNotThrow(() -> Sight.parse(JsonParser.parseString(sight.formatted(person.formatted("")))));
        for (String broken : List.of(sight.formatted(person.formatted(", \"says\": [\"x\"]")), sight.formatted(person.formatted(", \"does\": [{\"go\": [1, 1], \"wait\": 2}]")),
                sight.formatted(person.formatted(", \"pose\": \"flies\"")), sight.formatted(person.formatted(", \"after\": \"a\"")), sight.formatted(person.formatted(", \"after\": \"b\"")), sight.formatted(person.formatted(", \"name\": \"n\", \"who\": \"w\"")), "{\"place\": \"p\"}",
                "{\"people\": {\"a\": " + person.formatted("") + "}}", "{\"place\": \"p\", \"things\": [{\"at\": [0, 0]}]}", "{\"place\": \"p\", \"things\": [{\"prop\": \"x\", \"horse\": \"white\", \"at\": [0, 0]}]}",
                "{\"trail\": \"t\", \"at\": 3, \"side\": 4, \"strays\": 9, \"things\": [{\"prop\": \"x\", \"at\": [0, 0]}]}", "{\"place\": \"p\", \"things\": [{\"horse\": \"white\", \"at\": [0, 0], \"find\": {\"text\": \"f\"}}]}",
                "{\"place\": \"p\", \"things\": [{\"prop\": \"x\", \"at\": [0, 0], \"find\": {\"text\": \"f\"}}, {\"prop\": \"x\", \"at\": [9, 0], \"find\": {\"text\": \"f\"}}]}",
                "{\"carts\": {\"a\": {\"trail\": \"t\", \"from\": 3, \"to\": 9, \"props\": [\"cart\"], \"horse\": \"white\", \"skin\": \"s\"}}}")) {
            assertThrows(IllegalArgumentException.class, () -> Sight.parse(JsonParser.parseString(broken)), broken);
        }
    }
}
