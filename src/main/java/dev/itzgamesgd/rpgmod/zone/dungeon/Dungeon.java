package dev.itzgamesgd.rpgmod.zone.dungeon;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.Toughness;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.data.Json;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import dev.itzgamesgd.rpgmod.core.rule.Effect;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.resources.Identifier;

/**
 * Rooms to be fought through one after the other, read from {@code data/rpgmod/dungeons/<id>.json} (decision 0055).
 *
 * <pre>{@code
 * {
 *   "name": "dungeon.rpgmod.goblin_undercroft",
 *   "level": 4,                              // what a player should have; only shown
 *   "place": "forest_hunting",               // where the gate stands: a place slot, and x and z in its structure's plan
 *   "offset": [16, 39],
 *   "yaw": 90,                               // which way the gate faces, in the plan
 *   "road": "temple_road",                   // optional: the trail that ends at it, for those who look for it the first time
 *   "when": {...},                           // optional: whom it lets in, see Rules
 *   "start": [0, 3],                         // in the plan of the rooms, where everyone arrives and looks north
 *   "leave": [0, 6],                         // the way back out
 *   "rooms": [{
 *     "template": "test_dungeon_hall",       // structure/room/<template>.nbt; its second layer is the floor
 *     "at": [0, -24],                        // its middle, in the plan of the rooms
 *     "reach": 10,                           // from the middle to the walls
 *     "door": [0, -12],                      // from its middle; barred until the room is won. The last room has none
 *     "device": {...},                       // optional: what has to be solved before them, see Device
 *     "waves": [[{"mob": "rpgmod:mossear_goblin", "at": [-4, -5]}]]   // each comes when the one before is down
 *   }],
 *   "tougher": {"health": 2, "damage": 1.3}, // optional: times what its mobs usually have
 *   "rewards": [...],                        // effects, every time
 *   "first": [...],                          // optional: and these too the first time
 *   "story": {...}                           // optional: see Story
 * }
 * }</pre>
 */
public record Dungeon(String name, int level, String place, Spot gate, float yaw, Optional<String> road, Optional<Condition> when, Spot start, Spot leave, List<Room> rooms,
                      Toughness toughness, List<Effect> rewards, List<Effect> first, Optional<Story> story) {
    /**
     * What the last room holds for someone whose quest has them lose here, in place of its waves, and later has them clear
     * it (decision 0072): {@code "story":
     * {"wave": [...], "wakes": {"place": "plains_town", "offset": [6, 20], "yaw": 90}}}.
     */
    public record Story(List<Enemy> wave, Wakes wakes) {
    }

    /** Where they find themselves after it: a place slot, x and z in its structure's plan, and which way they look. */
    public record Wakes(String place, Spot at, float yaw) {
    }

    /** A column of a plan. */
    public record Spot(int x, int z) {
        static Spot parse(Fields fields, String field) {
            return parse(fields.get(field), fields.at(field));
        }

        static Spot parse(JsonElement at, String where) {
            if (!at.isJsonArray() || at.getAsJsonArray().size() != 2) throw new IllegalArgumentException(where + " must be [x, z]");
            return new Spot(Json.integer(at.getAsJsonArray().get(0), where + " x"), Json.integer(at.getAsJsonArray().get(1), where + " z"));
        }

        boolean within(int reach) {
            return Math.abs(x) <= reach && Math.abs(z) <= reach;
        }
    }

    public record Enemy(Identifier mob, Spot at) {
    }

    public record Room(Identifier template, Spot at, int reach, Optional<Spot> door, Optional<Device> device, List<List<Enemy>> waves) {
        static Room parse(JsonElement element, String where) {
            Fields fields = Fields.of(element, where);
            int reach = fields.whole("reach", 3, 24);
            List<List<Enemy>> waves = new ArrayList<>();
            if (fields.has("waves")) {
                for (JsonElement wave : fields.list("waves")) {
                    waves.add(wave(wave, where + ".waves[" + waves.size() + "]", reach));
                }
            }
            Room room = new Room(Identifier.fromNamespaceAndPath("rpgmod", "room/" + fields.text("template")), Spot.parse(fields, "at"), reach,
                    fields.has("door") ? Optional.of(Spot.parse(fields, "door")) : Optional.empty(),
                    fields.has("device") ? Optional.of(Device.parse(fields.get("device"), fields.at("device"), reach)) : Optional.empty(), List.copyOf(waves));
            fields.end();
            return room;
        }

        /** Whether one can walk through it as if it were not there. */
        boolean quiet() {
            return waves.isEmpty() && device.isEmpty();
        }
    }

    private static List<Enemy> wave(JsonElement wave, String at, int reach) {
        List<Enemy> enemies = new ArrayList<>();
        if (!wave.isJsonArray() || wave.getAsJsonArray().isEmpty()) throw new IllegalArgumentException(at + " must be a list of enemies");
        for (JsonElement one : wave.getAsJsonArray()) {
            Fields enemy = Fields.of(one, at + "[" + enemies.size() + "]");
            Spot spot = Spot.parse(enemy, "at");
            if (!spot.within(reach - 1)) throw new IllegalArgumentException(enemy.at("at") + " is not inside the room");
            enemies.add(new Enemy(Identifier.parse(enemy.text("mob")), spot));
            enemy.end();
        }
        return List.copyOf(enemies);
    }

    private static Story story(Fields fields, int reach) {
        Fields wakes = Fields.of(fields.get("wakes"), fields.at("wakes"));
        Story story = new Story(wave(fields.get("wave"), fields.at("wave"), reach),
                new Wakes(wakes.text("place"), Spot.parse(wakes, "offset"), (float) wakes.number("yaw", -360, 360)));
        wakes.end();
        fields.end();
        return story;
    }

    static Dungeon parse(JsonElement element) {
        Fields fields = Fields.of(element, "dungeon");
        List<Room> rooms = new ArrayList<>();
        for (JsonElement room : fields.list("rooms")) rooms.add(Room.parse(room, "rooms[" + rooms.size() + "]"));
        if (rooms.isEmpty() || rooms.getLast().waves().isEmpty()) throw new IllegalArgumentException("the last room must have waves");
        for (Room room : rooms) {
            if (room.door().isPresent() == (room == rooms.getLast())) throw new IllegalArgumentException("every room but the last needs a door: " + room.template());
        }
        Spot start = Spot.parse(fields, "start");
        Spot leave = Spot.parse(fields, "leave");
        Room entry = rooms.getFirst();
        for (Spot spot : List.of(start, leave)) {
            if (!new Spot(spot.x() - entry.at().x(), spot.z() - entry.at().z()).within(entry.reach())) throw new IllegalArgumentException("start and leave must be in the first room");
        }
        Dungeon dungeon = new Dungeon(fields.text("name"), fields.whole("level", 1, 1000), fields.text("place"), Spot.parse(fields, "offset"), (float) fields.number("yaw", -360, 360), fields.optionalText("road"),
                fields.has("when") ? Optional.of(Rules.condition(fields.get("when"), fields.at("when"))) : Optional.empty(), start, leave, List.copyOf(rooms),
                Toughness.parse(fields), Rules.effects(fields.list("rewards"), fields.at("rewards")), fields.has("first") ? Rules.effects(fields.list("first"), fields.at("first")) : List.of(),
                fields.has("story") ? Optional.of(story(Fields.of(fields.get("story"), fields.at("story")), rooms.getLast().reach())) : Optional.empty());
        fields.end();
        return dungeon;
    }

    /** Every mob that can turn up in it. */
    Stream<Identifier> mobs() {
        return Stream.concat(rooms.stream().flatMap(room -> room.waves().stream()), story.map(Story::wave).stream()).flatMap(List::stream).map(Enemy::mob).distinct();
    }

    /** How many rooms there is a fight in. */
    public int fights() {
        return (int) rooms.stream().filter(room -> !room.waves().isEmpty()).count();
    }
}
