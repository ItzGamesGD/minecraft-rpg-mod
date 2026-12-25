package dev.itzgamesgd.rpgmod.npc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/**
 * Nights in which a player stands by the people of a place (decision 0069), read from {@code data/rpgmod/defences/<id>.json}.
 * They are there from the first stage to the last of the quest that has a stage waiting for one of its nights.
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
 *       "says": ["say.rpgmod.patrol_captain.0"]     // when there is no fight, see Line
 *     }
 *   },
 *   "npcs": ["village_guard"],                      // npcs who strike at whatever comes near them
 *   "speaker": "patrol_captain",                    // who says all of what follows
 *   "wakes": {"at": [2, -4], "yaw": 180},           // where someone who fell gets up again
 *   "nights": [{
 *     "name": "defence.rpgmod.forest_village.1",
 *     "begins": "...", "won": "...",
 *     "waves": [{"says": "...", "parties": [{"from": [0, 62], "to": [0, 30], "mobs": ["rpgmod:mossear_goblin"]}]}]
 *   }]
 * }
 * }</pre>
 */
record Defence(String place, Map<String, Person> people, List<String> npcs, String speaker, Post wakes, List<Night> nights) {
    record Post(Line.Spot at, float yaw) {
    }

    record Person(String name, Post post, String skin, Identifier hand, boolean shield, boolean follows, List<Line> says) {
    }

    /** @param won said once the last of them is down */
    record Night(String name, String begins, String won, List<Wave> waves) {
    }

    record Wave(String says, List<Party> parties) {
    }

    /** They come from the one spot and make trouble around the other. */
    record Party(Line.Spot from, Line.Spot to, List<Identifier> mobs) {
    }

    static Defence parse(JsonElement element) {
        Fields fields = Fields.of(element, "defence");
        Map<String, Person> people = new LinkedHashMap<>();
        if (!(fields.get("people") instanceof JsonObject all) || all.isEmpty()) throw new IllegalArgumentException("people must be an object with someone in it");
        all.entrySet().forEach(person -> people.put(person.getKey(), person(Fields.of(person.getValue(), person.getKey()))));
        List<Night> nights = new ArrayList<>();
        for (JsonElement night : fields.list("nights")) nights.add(night(Fields.of(night, "nights[" + nights.size() + "]")));
        if (nights.isEmpty()) throw new IllegalArgumentException("nights is empty");
        Fields wakes = Fields.of(fields.get("wakes"), "wakes");
        Defence defence = new Defence(fields.text("place"), people, fields.has("npcs") ? fields.list("npcs").stream().map(JsonElement::getAsString).toList() : List.of(),
                fields.text("speaker"), post(wakes), List.copyOf(nights));
        wakes.end();
        fields.end();
        if (!people.containsKey(defence.speaker())) throw new IllegalArgumentException("speaker " + defence.speaker() + " is none of the people");
        return defence;
    }

    private static Post post(Fields fields) {
        return new Post(Line.Spot.parse(fields.get("at"), fields.at("at")), (float) fields.number("yaw", -360, 360));
    }

    private static Person person(Fields fields) {
        Person person = new Person(fields.text("name"), post(fields), fields.text("skin"), Identifier.parse(fields.text("hand")), yes(fields, "shield"), yes(fields, "follows"),
                fields.has("says") ? Line.parse(fields.list("says"), fields.at("says")) : List.of());
        fields.end();
        return person;
    }

    private static boolean yes(Fields fields, String field) {
        return fields.has(field) && fields.get(field).getAsBoolean();
    }

    private static Night night(Fields fields) {
        List<Wave> waves = new ArrayList<>();
        for (JsonElement wave : fields.list("waves")) waves.add(wave(Fields.of(wave, fields.at("waves") + "[" + waves.size() + "]")));
        if (waves.isEmpty()) throw new IllegalArgumentException(fields.at("waves") + " is empty");
        Night night = new Night(fields.text("name"), fields.text("begins"), fields.text("won"), List.copyOf(waves));
        fields.end();
        return night;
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
        people.values().stream().map(Person::hand).filter(item -> !BuiltInRegistries.ITEM.containsKey(item)).distinct().forEach(item -> problem.accept("gives someone unknown item " + item));
        people.values().stream().flatMap(person -> person.says().stream()).forEach(line -> line.check(problem));
        nights.stream().flatMap(night -> night.waves().stream()).flatMap(wave -> wave.parties().stream()).flatMap(party -> party.mobs().stream()).distinct()
                .filter(mob -> !BuiltInRegistries.ENTITY_TYPE.containsKey(mob)).forEach(mob -> problem.accept("sends unknown mob " + mob));
    }
}
