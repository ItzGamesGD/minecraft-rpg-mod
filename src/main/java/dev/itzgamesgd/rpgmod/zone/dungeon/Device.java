package dev.itzgamesgd.rpgmod.zone.dungeon;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.zone.dungeon.Dungeon.Spot;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * What a room of a dungeon has to be freed of before its fight begins, or before its door opens if there is none
 * (decision 0094). All spots are counted from the middle of the room.
 *
 * <pre>{@code
 * "device": {"type": "stones",             // they light up one after another, and are to be woken in that order
 *            "at": [[-6, -6], [6, -6]],    // where they stand
 *            "damage": 6}                  // of the stone that shoots up around a wrong one
 * "device": {"type": "spikes",             // stone shoots out of the floor, until the stone behind it is woken
 *            "end": [0, -14],              // where that stands
 *            "damage": 8,
 *            "warned": 22,                 // ticks from the red on the floor until it does
 *            "every": 30,                  // and from one time to the next
 *            "beats": [[[-5, 8, 5, 10]]]}  // one time after another, again and again: stretches of floor as [x, z, x, z]
 * }</pre>
 */
public interface Device {
    /** Puts it up in a room that has just been built. */
    Working build(ServerLevel level, BlockPos middle, Dungeons dungeons);

    /** Every spot something of it stands on. */
    List<Spot> stands();

    /** One copy of it. */
    interface Working {
        /** Every tick from when the first of them walked in, until it is solved. */
        void tick(ServerLevel level, List<ServerPlayer> here);

        /** Whether this block is one of its stones that has something to say to whoever touches it. */
        boolean touched(ServerLevel level, BlockPos at, ServerPlayer by);

        boolean solved();

        /** Its stones, in the order in which they are to be woken. For tests. */
        List<BlockPos> order();

        /** For operators and tests. */
        void solve(ServerLevel level);
    }

    /** From one corner to the other, both of them within it. */
    record Stretch(int x0, int z0, int x1, int z1) {
        private static Stretch parse(JsonElement element, String where, int reach) {
            if (!element.isJsonArray() || element.getAsJsonArray().size() != 4) throw new IllegalArgumentException(where + " must be [x, z, x, z]");
            int[] at = new int[4];
            for (int i = 0; i < 4; i++) at[i] = dev.itzgamesgd.rpgmod.core.data.Json.integer(element.getAsJsonArray().get(i), where);
            if (at[0] > at[2] || at[1] > at[3]) throw new IllegalArgumentException(where + " must begin at its north-west corner");
            if (!new Spot(at[0], at[1]).within(reach) || !new Spot(at[2], at[3]).within(reach)) throw new IllegalArgumentException(where + " is not inside the room");
            return new Stretch(at[0], at[1], at[2], at[3]);
        }

        boolean holds(int x, int z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1;
        }
    }

    static Device parse(JsonElement element, String where, int reach) {
        Fields fields = Fields.of(element, where);
        String type = fields.text("type");
        Device device = switch (type) {
            case "stones" -> stones(fields, reach);
            case "spikes" -> spikes(fields, reach);
            default -> throw new IllegalArgumentException(fields.at("type") + " knows nothing called " + type);
        };
        fields.end();
        return device;
    }

    private static Device stones(Fields fields, int reach) {
        List<Spot> at = new ArrayList<>();
        for (JsonElement one : fields.list("at")) at.add(Spot.parse(one, fields.at("at") + "[" + at.size() + "]"));
        if (at.size() < 2 || at.size() > 8 || new HashSet<>(at).size() != at.size()) throw new IllegalArgumentException(fields.at("at") + " must be 2 to 8 different spots");
        if (!at.stream().allMatch(spot -> spot.within(reach - 1))) throw new IllegalArgumentException(fields.at("at") + " has a stone in the wall");
        return new WakingStones(List.copyOf(at), fields.number("damage", 0, 1000));
    }

    private static Device spikes(Fields fields, int reach) {
        List<List<Stretch>> beats = new ArrayList<>();
        for (JsonElement beat : fields.list("beats")) {
            String where = fields.at("beats") + "[" + beats.size() + "]";
            if (!beat.isJsonArray() || beat.getAsJsonArray().isEmpty()) throw new IllegalArgumentException(where + " must be a list of stretches");
            List<Stretch> stretches = new ArrayList<>();
            for (JsonElement one : beat.getAsJsonArray()) stretches.add(Stretch.parse(one, where + "[" + stretches.size() + "]", reach));
            beats.add(List.copyOf(stretches));
        }
        if (beats.isEmpty()) throw new IllegalArgumentException(fields.at("beats") + " is empty");
        Spot end = Spot.parse(fields, "end");
        if (!end.within(reach - 1)) throw new IllegalArgumentException(fields.at("end") + " is not inside the room");
        if (beats.stream().flatMap(List::stream).anyMatch(stretch -> stretch.holds(end.x(), end.z()))) throw new IllegalArgumentException(fields.at("end") + " is never safe");
        int warned = fields.whole("warned", 12, 100);
        return new SpikedFloor(end, fields.number("damage", 0, 1000), warned, fields.whole("every", 10, 200), List.copyOf(beats));
    }
}
