package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.sound.Music;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/**
 * Nights in which a player stands by the people of a place (decision 0070), read from {@code data/rpgmod/defences/<id>.json}.
 * They are there from the first stage to the last of the quest that has a stage waiting for one of its nights, or only
 * during that stage if they {@code meet} there.
 *
 * <pre>{@code
 * {
 *   "place": "forest_village",
 *   "people": {                                     // everyone who fights
 *     "patrol_captain": {
 *       "name": "npc.rpgmod.patrol_captain",
 *       "at": [0, 24], "yaw": 0,                    // in the structure's own plan, like an npc's
 *       "skin": "knight", "hand": "minecraft:iron_sword", "shield": true,
 *       "follows": false,                           // true: stays with the player instead of there
 *       "fights": true,                             // false: keeps out of it
 *       "says": ["say.rpgmod.patrol_captain.0"]     // when there is no fight, see Line
 *     }
 *   },
 *   "npcs": ["village_guard"],                      // npcs who strike at whatever comes near them
 *   "speaker": "patrol_captain",                    // who says all of what follows
 *   "wakes": {"at": [2, -4], "yaw": 180},           // where someone who fell gets up again
 *   "meets": false,                                 // optional
 *   "within": 42,                                   // optional: how near the middle a night begins
 *   "music": "rpgmod:music.boss",                   // optional: for as long as they fight; the rest of the night has none
 *   "fell": ["message...", "message..."],           // optional: what whoever fell reads as they get up
 *   "nights": [{
 *     "name": "defence.rpgmod.forest_village.1",
 *     "begins": "...", "won": "...",
 *     "opening": {...},                             // optional: see Opening
 *     "waves": [{"says": "...", "parties": [{"from": [0, 62], "to": [0, 30], "mobs": ["rpgmod:mossear_goblin"]}]}]
 *   }]
 * }
 * }</pre>
 */
record Defence(String place, Map<String, Person> people, List<String> npcs, String speaker, Post wakes, boolean meets, double within, Optional<Music> music, List<String> fell, List<Night> nights) {
    private static final double WITHIN = 42;
    private static final List<String> FELL = List.of("message.rpgmod.defence.fell", "message.rpgmod.defence.fell.again");

    record Post(Line.Spot at, float yaw) {
    }

    record Person(String name, Post post, String skin, Identifier hand, boolean shield, boolean follows, boolean fights, List<Line> says) {
    }

    /** @param won said once the last of them is down */
    record Night(String name, String begins, Optional<Opening> opening, String won, List<Wave> waves) {
    }

    /**
     * What is said once it is dark and before anyone comes, as in a trade that the player listens in on (decision 0072).
     * There is no horn and no count of enemies then, and those of the people who do not fight come over once it is won.
     *
     * <pre>{@code
     * "opening": {
     *   "hides": {"at": [-6, 14], "yaw": 200},                       // where the players find themselves
     *   "stands": {"merchant": {"at": [0, 4], "yaw": 180}},          // which of the people stand elsewhere until the fight
     *   "strangers": {"buyer": {...}, "mercenary": {...}},           // like people, there only until then
     *   "fighter": "mercenary",                                      // which of them the first wave is: it stands where he stood
     *   "lines": [{"who": "buyer", "says": "..."}],
     *   "again": {"begins": "...", "lines": [...]}                   // in place of the above, and of what the first wave says, for whoever has fallen in it
     * }
     * }</pre>
     *
     * Of the strangers only those are there who have something to say. All but the fighter are gone in a puff of smoke.
     */
    record Opening(Post hides, Map<String, Post> stands, Map<String, Person> strangers, String fighter, List<Said> lines, String beginsAgain, List<Said> again) {
        List<Said> lines(boolean second) {
            return second ? again : lines;
        }
    }

    record Said(String who, String text) {
    }

    record Wave(String says, List<Party> parties) {
    }

    /** They come from the one spot and make trouble around the other. */
    record Party(Line.Spot from, Line.Spot to, List<Identifier> mobs) {
    }

    static Defence parse(JsonElement element) {
        Fields fields = Fields.of(element, "defence");
        Map<String, Person> people = people(fields, "people");
        List<Night> nights = new ArrayList<>();
        for (JsonElement night : fields.list("nights")) nights.add(night(Fields.of(night, "nights[" + nights.size() + "]"), people));
        if (nights.isEmpty()) throw new IllegalArgumentException("nights is empty");
        Fields wakes = Fields.of(fields.get("wakes"), "wakes");
        Defence defence = new Defence(fields.text("place"), people, fields.has("npcs") ? fields.list("npcs").stream().map(JsonElement::getAsString).toList() : List.of(),
                fields.text("speaker"), post(wakes), yes(fields, "meets"), fields.has("within") ? fields.number("within", 4, WITHIN) : WITHIN,
                fields.optionalText("music").map(Identifier::parse).map(Music::round),
                fields.has("fell") ? fields.list("fell").stream().map(JsonElement::getAsString).toList() : FELL, List.copyOf(nights));
        wakes.end();
        fields.end();
        if (defence.fell().size() != 2) throw new IllegalArgumentException("fell must be two texts");
        if (!people.containsKey(defence.speaker())) throw new IllegalArgumentException("speaker " + defence.speaker() + " is none of the people");
        return defence;
    }

    private static Map<String, Person> people(Fields fields, String field) {
        if (!(fields.get(field) instanceof JsonObject all) || all.isEmpty()) throw new IllegalArgumentException(fields.at(field) + " must be an object with someone in it");
        Map<String, Person> people = new LinkedHashMap<>();
        all.entrySet().forEach(person -> people.put(person.getKey(), person(Fields.of(person.getValue(), person.getKey()))));
        return people;
    }

    private static Post post(Fields fields) {
        return new Post(Line.Spot.parse(fields.get("at"), fields.at("at")), (float) fields.number("yaw", -360, 360));
    }

    private static Person person(Fields fields) {
        Person person = new Person(fields.text("name"), post(fields), fields.text("skin"), Identifier.parse(fields.text("hand")), yes(fields, "shield"), yes(fields, "follows"),
                !fields.has("fights") || yes(fields, "fights"),
                fields.has("says") ? Line.parse(fields.list("says"), fields.at("says")) : List.of());
        fields.end();
        return person;
    }

    private static boolean yes(Fields fields, String field) {
        return fields.has(field) && fields.get(field).getAsBoolean();
    }

    private static Night night(Fields fields, Map<String, Person> people) {
        List<Wave> waves = new ArrayList<>();
        for (JsonElement wave : fields.list("waves")) waves.add(wave(Fields.of(wave, fields.at("waves") + "[" + waves.size() + "]")));
        if (waves.isEmpty()) throw new IllegalArgumentException(fields.at("waves") + " is empty");
        Night night = new Night(fields.text("name"), fields.text("begins"),
                fields.has("opening") ? Optional.of(opening(Fields.of(fields.get("opening"), fields.at("opening")), people)) : Optional.empty(), fields.text("won"), List.copyOf(waves));
        fields.end();
        return night;
    }

    private static Opening opening(Fields fields, Map<String, Person> people) {
        Map<String, Post> stands = new LinkedHashMap<>();
        if (!(fields.get("stands") instanceof JsonObject all)) throw new IllegalArgumentException(fields.at("stands") + " must be an object");
        all.entrySet().forEach(who -> stands.put(who.getKey(), whole(Fields.of(who.getValue(), fields.at("stands") + "." + who.getKey()))));
        Map<String, Person> strangers = people(fields, "strangers");
        Fields again = Fields.of(fields.get("again"), fields.at("again"));
        Opening opening = new Opening(whole(Fields.of(fields.get("hides"), fields.at("hides"))), stands, strangers, fields.text("fighter"), said(fields), again.text("begins"), said(again));
        again.end();
        fields.end();
        stands.keySet().stream().filter(who -> !people.containsKey(who)).findFirst().ifPresent(who -> {
            throw new IllegalArgumentException(fields.at("stands") + " names " + who + ", who is none of the people");
        });
        if (!strangers.containsKey(opening.fighter())) throw new IllegalArgumentException(fields.at("fighter") + " " + opening.fighter() + " is none of the strangers");
        for (List<Said> lines : List.of(opening.lines(), opening.again())) {
            if (lines.stream().noneMatch(line -> line.who().equals(opening.fighter()))) throw new IllegalArgumentException(fields.at("fighter") + " must say something both times, or he is not there");
            lines.stream().map(Said::who).filter(who -> !people.containsKey(who) && !strangers.containsKey(who)).findFirst().ifPresent(who -> {
                throw new IllegalArgumentException(who + " says something and is nobody");
            });
        }
        return opening;
    }

    private static Post whole(Fields fields) {
        Post post = post(fields);
        fields.end();
        return post;
    }

    private static List<Said> said(Fields fields) {
        List<Said> lines = new ArrayList<>();
        for (JsonElement line : fields.list("lines")) {
            Fields one = Fields.of(line, fields.at("lines") + "[" + lines.size() + "]");
            lines.add(new Said(one.text("who"), one.text("says")));
            one.end();
        }
        return List.copyOf(lines);
    }

    private static Wave wave(Fields fields) {
        List<Party> parties = new ArrayList<>();
        for (JsonElement one : fields.list("parties")) {
            Fields party = Fields.of(one, fields.at("parties") + "[" + parties.size() + "]");
            List<Identifier> mobs = party.list("mobs").stream().map(mob -> Identifier.parse(mob.getAsString())).toList();
            if (mobs.isEmpty()) throw new IllegalArgumentException(party.at("mobs") + " is empty");
            parties.add(new Party(Line.Spot.parse(party.get("from"), party.at("from")), Line.Spot.parse(party.get("to"), party.at("to")), mobs));
            party.end();
        }
        if (parties.isEmpty()) throw new IllegalArgumentException(fields.at("parties") + " is empty");
        Wave wave = new Wave(fields.text("says"), List.copyOf(parties));
        fields.end();
        return wave;
    }

    void check(Consumer<String> problem) {
        npcs.stream().filter(npc -> !DataFolders.has("npcs", RpgIds.id(npc))).forEach(npc -> problem.accept("names unknown npc " + npc));
        Stream.concat(people.values().stream(), nights.stream().flatMap(night -> night.opening().stream()).flatMap(opening -> opening.strangers().values().stream())).map(Person::hand).filter(item -> !BuiltInRegistries.ITEM.containsKey(item)).distinct().forEach(item -> problem.accept("gives someone unknown item " + item));
        people.values().stream().flatMap(person -> person.says().stream()).forEach(line -> line.check(problem));
        nights.stream().flatMap(night -> night.waves().stream()).flatMap(wave -> wave.parties().stream()).flatMap(party -> party.mobs().stream()).distinct()
                .filter(mob -> !BuiltInRegistries.ENTITY_TYPE.containsKey(mob)).forEach(mob -> problem.accept("sends unknown mob " + mob));
    }
}
