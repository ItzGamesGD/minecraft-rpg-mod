package dev.itzgamesgd.rpgmod.quest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.data.Json;
import dev.itzgamesgd.rpgmod.core.interact.Saying;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Effect;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;

/**
 * Things to do one after the other and what comes of it, read from {@code data/rpgmod/quests/<id>.json}
 * (decision 0036).
 *
 * <pre>{@code
 * {
 *   "category": "main",
 *   "order": 10,                                         // main quests come one after the other, lowest first
 *   "name": "quest.rpgmod.first_road",
 *   "stages": [
 *     { "text": "quest.rpgmod.first_road.farmer",        // the line on the screen, a translation key; its last word is the stage's name
 *       "target": {"npc": "village_farmer"},             // where the arrow points, see Target
 *       "event": "rpgmod:delivered",                     // what the stage waits for, see KINDS
 *       "match": {"npc": "village_farmer", "material": "iron_scrap"},
 *       "count": 3,                                      // how many; only for kills, deliveries and dungeons, 1 if left out
 *       "lines": {"ask": "...", "lacking": "...", "done": "..."},   // or a list, said one after the other; in a talk each may be a Saying with answers
 *       "effects": [{"type": "rpgmod:unlock", "unlock": "bandit_request"}], // optional: what happens when the stage ends, see Rules
 *       "again": "quest.rpgmod.bandit_chief.again",      // optional, kills, defences and escorts only: the line after a fight was lost
 *       "traces": {"trail": "forest_road", "from": 660, "at": 620},   // optional: splinters of violet stone along a road, and from there to the target (decisions 0071, 0079)
 *       "walks": "plains_town",                          // optional, setting out only: whoever enters that place on foot has no need to go along (decision 0085)
 *       "speaks_first": true,                            // optional, talks only: whoever is still beside them need not ask (decision 0068)
 *       "scene": "chased_man" }                          // optional: who of the story is around meanwhile, a file of scenes (decision 0057)
 *   ],
 *   "rewards": [{"type": "rpgmod:give_money", "amount": 100}]   // effects too; once, after the last stage
 * }
 * }</pre>
 */
public record Quest(int order, String name, Optional<Giver> giver, List<Stage> stages, List<Effect> rewards) {
    static final String PLACE_ENTERED = "rpgmod:place_entered";
    static final String REGION_ENTERED = "rpgmod:region_entered";
    static final String TALKED_TO = "rpgmod:talked_to";
    static final String MOB_KILLED = "rpgmod:mob_killed";
    static final String DELIVERED = "rpgmod:delivered";
    static final String DUNGEON_CLEARED = "rpgmod:dungeon_cleared";
    /** The person of that scene has turned up. */
    static final String SCENE_BEGUN = "rpgmod:scene_begun";
    /** That person has said all they had to say. */
    static final String SCENE_TOLD = "rpgmod:scene_told";
    /** Someone lay in wait, and the player has lost to them: a file of {@code ambushes}. */
    static final String AMBUSHED = "rpgmod:ambushed";
    /** The player has fallen to what the story keeps in a dungeon (decision 0070). */
    static final String DUNGEON_LOST = "rpgmod:dungeon_lost";
    /** The player has stood by the people of a place through one of its nights: a file of {@code defences}, and which night. */
    static final String DEFENDED = "rpgmod:defended";
    /** The player has seen a cart safely along its road: a file of {@code escorts} (decision 0071). */
    static final String ESCORTED = "rpgmod:escorted";
    /** The player has looked into something: a file of {@code finds}, or a sight with something to look into. */
    static final String SEARCHED = "rpgmod:searched";
    /**
     * The player has agreed to what somebody asks of them: they say {@code ask}, {@code offer} is the yes, and {@code done} what
     * they say to it. Only a favor begins like this (decision 0085): the main path is never turned down.
     */
    static final String AGREED = "rpgmod:agreed";
    /** The player has gone along with somebody: they say {@code ask}, and {@code offer} is the answer that leaves at once (decision 0079). */
    static final String SET_OUT = "rpgmod:set_out";
    /** Not something that happens: the stage's {@code when} holds, however long it has. */
    static final String CONDITION = "rpgmod:condition";

    /** What the npc says when the stage is at them: before, when there is too little, and when it is done. */
    static final String ASK = "ask";
    static final String LACKING = "lacking";
    static final String DONE = "done";
    static final String OFFER = "offer";

    /** @param match exactly these fields  @param lines exactly these lines */
    private record Kind(Set<String> match, boolean counted, Set<String> lines) {
    }

    private static final Map<String, Kind> KINDS = Map.ofEntries(
            Map.entry(PLACE_ENTERED, new Kind(Set.of("place"), false, Set.of())),
            Map.entry(REGION_ENTERED, new Kind(Set.of("region"), false, Set.of())),
            Map.entry(TALKED_TO, new Kind(Set.of("npc"), false, Set.of(DONE))),
            // An entity type, or a tag of them with '#'.
            Map.entry(MOB_KILLED, new Kind(Set.of("mob"), true, Set.of())),
            Map.entry(DELIVERED, new Kind(Set.of("npc", "material"), true, Set.of(ASK, LACKING, DONE))),
            Map.entry(DUNGEON_CLEARED, new Kind(Set.of("dungeon"), true, Set.of())),
            Map.entry(DUNGEON_LOST, new Kind(Set.of("dungeon"), false, Set.of())),
            Map.entry(DEFENDED, new Kind(Set.of("defence", "night"), false, Set.of())),
            Map.entry(ESCORTED, new Kind(Set.of("escort"), false, Set.of())),
            Map.entry(SCENE_BEGUN, new Kind(Set.of("scene"), false, Set.of())),
            Map.entry(SCENE_TOLD, new Kind(Set.of("scene"), false, Set.of())),
            Map.entry(AMBUSHED, new Kind(Set.of("ambush"), false, Set.of())),
            Map.entry(SET_OUT, new Kind(Set.of("npc"), false, Set.of(ASK, OFFER))),
            Map.entry(AGREED, new Kind(Set.of("npc"), false, Set.of(ASK, OFFER, DONE))),
            // What was in it.
            Map.entry(SEARCHED, new Kind(Set.of("find"), false, Set.of(DONE))),
            // The npc the stage points to says it until then. Without one there is nobody to say it.
            Map.entry(CONDITION, new Kind(Set.of(), false, Set.of(ASK))));

    /** Where the arrow points: {@code "forest_village"}, {@code {"npc": "village_guard"}}, {@code {"dungeon": "goblin_undercroft"}}, {@code {"find": "bandit_box"}}, {@code {"escort": "merchant_cart"}} or {@code {"trail": "forest_road", "at": 270}}. */
    public sealed interface Target {
        record Place(String id) implements Target {
        }

        record Npc(String id) implements Target {
        }

        /** The way into it. */
        record Dungeon(String id) implements Target {
        }

        record Find(String id) implements Target {
        }

        /** Wherever that cart is. */
        record Escort(String id) implements Target {
        }

        record Trail(String id, int at) implements Target {
        }
    }

    /**
     * Who asks the player to take this quest on, and what is shown before they do. Left out on quests that begin by
     * themselves.
     *
     * @param npc   who gives it
     * @param hint  where to go next, shown on the screen and when the earlier quest ends
     * @param lines what they say before offering it; empty when stage 1 already talks to them
     * @param offer the answer that accepts the quest
     * @param done  what they say once it is accepted; empty when stage 1 already talks to them
     */
    public record Giver(String npc, String hint, List<Saying> lines, String offer, Optional<String> done) {
        public Giver {
            lines = List.copyOf(lines);
        }

        /** Whether stage 1 already holds what they say. */
        boolean usesFirstStage() {
            return lines.isEmpty();
        }

        Stream<String> keys() {
            return Stream.concat(Stream.of(hint, offer),
                    Stream.concat(done.stream(), lines.stream().flatMap(Saying::keys)));
        }
    }

    /** What somebody lost on their way: along a road from one spot of it to another, and straight on from there to the target. */
    record Traces(Target.Trail from, Target.Trail turns) {
    }

    public record Stage(String text, Target target, String event, Map<String, String> match, int count, Map<String, List<Saying>> lines,
                        Optional<Condition> when, List<Effect> effects, Optional<String> again, Optional<String> scene, boolean speaksFirst, Optional<Traces> traces, Optional<String> walks) {
        public Stage {
            effects = List.copyOf(effects);
            match = Map.copyOf(match);
            lines = Map.copyOf(lines);
        }

        /** What a stage is called within its quest: the last word of its text. */
        String name() {
            return text.substring(text.lastIndexOf('.') + 1);
        }

        /** Whether the stage waits for this, with this value in this field. */
        boolean waitsFor(String happened, String field, String value) {
            return event.equals(happened) && value.equals(match.get(field));
        }

        /** What the npc says then, one after the other. */
        List<Saying> sayings(String which) {
            return lines.getOrDefault(which, List.of());
        }

        /** The same where it is nothing but words. */
        List<Component> said(String which) {
            return sayings(which).stream().<Component>map(saying -> Component.translatable(saying.text())).toList();
        }
    }

    public Quest {
        stages = List.copyOf(stages);
        rewards = List.copyOf(rewards);
    }

    /** How many stages come before the one of that name, if there is one. */
    OptionalInt before(String stage) {
        return IntStream.range(0, stages.size()).filter(i -> stages.get(i).name().equals(stage)).findFirst();
    }

    static Quest parse(JsonElement element) {
        JsonObject json = object(element, "the file");
        only(json, Set.of("category", "order", "name", "giver", "stages", "rewards"), "the file");
        String category = text(json, "category", "the file");
        // The others wait for a way to show and pick more than one quest.
        if (!category.equals("main")) throw new IllegalArgumentException("category " + category + " does not exist, only main");
        if (!json.has("order")) throw new IllegalArgumentException("the file needs order");
        if (!json.has("stages") || !json.get("stages").isJsonArray() || json.getAsJsonArray("stages").isEmpty()) {
            throw new IllegalArgumentException("stages must be a list with at least one stage");
        }
        List<Stage> stages = new ArrayList<>();
        for (JsonElement entry : json.getAsJsonArray("stages")) stages.add(stage(entry, "stage " + (stages.size() + 1)));
        if (stages.stream().anyMatch(stage -> stage.event().equals(AGREED))) throw new IllegalArgumentException("nobody is asked whether they go on with a quest");
        Optional<Giver> giver = json.has("giver") ? Optional.of(giver(object(json.get("giver"), "giver"), stages.getFirst())) : Optional.empty();
        return new Quest(Json.integer(json.get("order"), "order"), text(json, "name", "the file"), giver, stages,
                effects(json, "rewards", "rewards"));
    }

    private static Giver giver(JsonObject json, Stage first) {
        only(json, Set.of("npc", "hint", "offer", "lines", "done"), "giver");
        String npc = text(json, "npc", "giver");
        String hint = text(json, "hint", "giver");
        String offer = text(json, "offer", "giver");
        List<Saying> lines = json.has("lines") ? Saying.parse(json.get("lines"), "giver.lines") : List.of();
        if (!lines.isEmpty() && lines.stream().noneMatch(Saying::always)) throw new IllegalArgumentException("giver.lines needs something without a condition");
        Optional<String> done = json.has("done") ? Optional.of(text(json, "done", "giver")) : Optional.empty();
        boolean talks = first.waitsFor(TALKED_TO, "npc", npc);
        if (talks && (!lines.isEmpty() || done.isPresent())) throw new IllegalArgumentException("giver lines belong in stage 1 when stage 1 already talks to " + npc);
        if (!talks && lines.isEmpty()) throw new IllegalArgumentException("giver needs lines when stage 1 does not talk to " + npc);
        return new Giver(npc, hint, lines, offer, done);
    }

    /** Also what a guild request asks for (decision 0054). */
    static Stage stage(JsonElement element, String where) {
        JsonObject json = object(element, where);
        only(json, Set.of("text", "target", "event", "match", "count", "lines", "when", "effects", "again", "scene", "speaks_first", "traces", "walks"), where);
        String event = text(json, "event", where);
        Kind kind = KINDS.get(event);
        if (kind == null) throw new IllegalArgumentException(where + " waits for unknown event " + event);
        if (!kind.counted && json.has("count")) throw new IllegalArgumentException(where + ": " + event + " has no count");
        if (!Set.of(MOB_KILLED, DEFENDED, ESCORTED).contains(event) && json.has("again")) throw new IllegalArgumentException(where + ": " + event + " cannot be lost, so it has no again");
        if (event.equals(CONDITION) != json.has("when")) throw new IllegalArgumentException(where + ": when belongs to " + CONDITION + " and only there");
        if (Set.of(SCENE_BEGUN, SCENE_TOLD).contains(event) && json.has("scene")) throw new IllegalArgumentException(where + ": the scene it waits for is the one that is on");
        if (!event.equals(TALKED_TO) && json.has("speaks_first")) throw new IllegalArgumentException(where + ": speaks_first belongs to " + TALKED_TO + " and only there");
        if (!event.equals(SET_OUT) && json.has("walks")) throw new IllegalArgumentException(where + ": walks belongs to " + SET_OUT + " and only there");
        Map<String, String> match = exactly(json, "match", kind.match, where);
        if (event.equals(DEFENDED) && !match.get("night").matches("[1-9]")) throw new IllegalArgumentException(where + ".match.night must be from 1 to 9");
        Target target = target(json, where);
        Set<String> lines = event.equals(CONDITION) && !(target instanceof Target.Npc) ? Set.of() : kind.lines;
        return new Stage(text(json, "text", where), target, event, match,
                json.has("count") ? positive(json.get("count"), where + ".count") : 1, lines(json, event, lines, where),
                json.has("when") ? Optional.of(Rules.condition(json.get("when"), where + ".when")) : Optional.empty(), effects(json, "effects", where + ".effects"),
                json.has("again") ? Optional.of(text(json, "again", where)) : Optional.empty(),
                json.has("scene") ? Optional.of(text(json, "scene", where)) : Optional.ofNullable(match.get("scene")),
                json.has("speaks_first") && json.get("speaks_first").getAsBoolean(),
                json.has("traces") ? Optional.of(traces(object(json.get("traces"), where + ".traces"), where + ".traces")) : Optional.empty(),
                json.has("walks") ? Optional.of(text(json, "walks", where)) : Optional.empty());
    }

    private static Target target(JsonObject stage, String where) {
        if (!stage.has("target") || !stage.get("target").isJsonObject()) return new Target.Place(text(stage, "target", where));
        JsonObject json = stage.getAsJsonObject("target");
        where += ".target";
        if (json.has("npc")) {
            only(json, Set.of("npc"), where);
            return new Target.Npc(text(json, "npc", where));
        }
        if (json.has("dungeon")) {
            only(json, Set.of("dungeon"), where);
            return new Target.Dungeon(text(json, "dungeon", where));
        }
        if (json.has("find")) {
            only(json, Set.of("find"), where);
            return new Target.Find(text(json, "find", where));
        }
        if (json.has("escort")) {
            only(json, Set.of("escort"), where);
            return new Target.Escort(text(json, "escort", where));
        }
        return trail(json, where);
    }

    private static Target.Trail trail(JsonObject json, String where) {
        only(json, Set.of("trail", "at"), where);
        if (!json.has("at")) throw new IllegalArgumentException(where + " needs at");
        return new Target.Trail(text(json, "trail", where), Json.integer(json.get("at"), where + ".at"));
    }

    private static Traces traces(JsonObject json, String where) {
        only(json, Set.of("trail", "from", "at"), where);
        if (!json.has("from") || !json.has("at")) throw new IllegalArgumentException(where + " needs from and at");
        String trail = text(json, "trail", where);
        return new Traces(new Target.Trail(trail, Json.integer(json.get("from"), where + ".from")), new Target.Trail(trail, Json.integer(json.get("at"), where + ".at")));
    }

    private static List<Effect> effects(JsonObject json, String key, String where) {
        if (!json.has(key)) return List.of();
        if (!json.get(key).isJsonArray()) throw new IllegalArgumentException(where + " must be a list");
        return Rules.effects(json.getAsJsonArray(key).asList(), where);
    }

    /** The texts of an object that has to have exactly these fields. */
    private static Map<String, String> exactly(JsonObject json, String key, Set<String> fields, String where) {
        JsonObject inner = inner(json, key, fields, where);
        Map<String, String> read = new HashMap<>();
        fields.forEach(field -> read.put(field, text(inner, field, where + "." + key)));
        return read;
    }

    /** A field nobody looks at would be a rule that does not hold, so there are none. */
    private static JsonObject inner(JsonObject json, String key, Set<String> fields, String where) {
        JsonObject inner = json.has(key) ? object(json.get(key), where + "." + key) : new JsonObject();
        if (!inner.keySet().equals(fields)) throw new IllegalArgumentException(where + "." + key + " must have exactly " + new TreeSet<>(fields));
        return inner;
    }

    private static Map<String, List<Saying>> lines(JsonObject json, String event, Set<String> fields, String where) {
        JsonObject inner = inner(json, "lines", fields, where);
        Map<String, List<Saying>> read = new HashMap<>();
        for (String field : fields) {
            List<Saying> all = Saying.parse(inner.get(field), where + ".lines." + field);
            // Only somebody who is asked something waits for an answer.
            boolean talks = field.equals(ASK) || event.equals(TALKED_TO);
            if (!talks && !all.stream().allMatch(Saying::plain)) throw new IllegalArgumentException(where + ".lines." + field + " must be texts");
            if (all.stream().noneMatch(Saying::always)) throw new IllegalArgumentException(where + ".lines." + field + " needs something without a condition");
            // It is shown in large words, with one line below.
            if (event.equals(SEARCHED) && all.size() > 2) throw new IllegalArgumentException(where + ".lines." + field + " has room for two lines");
            // The answer to handing something over is one.
            if (Set.of(DELIVERED, AGREED).contains(event) && !field.equals(ASK) && all.size() > 1) throw new IllegalArgumentException(where + ".lines." + field + " is only one line");
            read.put(field, all);
        }
        return read;
    }

    private static void only(JsonObject json, Set<String> known, String where) {
        for (String key : json.keySet()) {
            if (!known.contains(key)) throw new IllegalArgumentException(where + " has unknown field " + key);
        }
    }

    private static int positive(JsonElement value, String where) {
        int number = Json.integer(value, where);
        if (number < 1) throw new IllegalArgumentException(where + " must be at least 1");
        return number;
    }

    private static JsonObject object(JsonElement element, String where) {
        if (!element.isJsonObject()) throw new IllegalArgumentException(where + " is not a JSON object");
        return element.getAsJsonObject();
    }

    private static String text(JsonObject json, String key, String where) {
        if (!json.has(key) || !json.get(key).isJsonPrimitive() || json.get(key).getAsString().isBlank()) {
            throw new IllegalArgumentException(where + " needs " + key);
        }
        return json.get(key).getAsString();
    }
}
