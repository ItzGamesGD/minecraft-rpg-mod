package dev.itzgamesgd.rpgmod.level.growth;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.Stat;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.data.Json;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * How players grow, read from {@code data/rpgmod/growth/player.json}:
 *
 * <pre>{@code
 * {
 *   "experience": [30, 50, 80],   // for level 2, 3 and 4; the list ends at the highest level there is
 *   "points_per_level": 3,        // stat points
 *   "skill_points_per_level": 1,
 *   "stats": { "health": { "per_level": 2, "per_point": 1 }, ... }  // every Stat
 * }
 * }</pre>
 */
record GrowthTable(List<Integer> experience, int pointsPerLevel, int skillPointsPerLevel, Map<Stat, Gain> stats) {
    record Gain(double perLevel, double perPoint) {
        static final Gain NONE = new Gain(0, 0);
    }

    /** While the file cannot be read: nobody grows, and nothing breaks. */
    static final GrowthTable NONE = new GrowthTable(List.of(), 0, 0, Map.of());

    GrowthTable {
        experience = List.copyOf(experience);
        stats = Map.copyOf(stats);
    }

    static GrowthTable parse(JsonElement json) {
        Fields fields = Fields.of(json, "growth");
        List<Integer> experience = new ArrayList<>();
        for (JsonElement entry : fields.list("experience")) {
            String at = fields.at("experience") + "[" + experience.size() + "]";
            int needed = Json.integer(entry, at);
            if (needed < 1) throw new IllegalArgumentException(at + " must be at least 1");
            experience.add(needed);
        }
        int points = fields.whole("points_per_level", 0, 100);
        int skillPoints = fields.whole("skill_points_per_level", 0, 100);
        Fields given = Fields.of(fields.get("stats"), fields.at("stats"));
        Map<Stat, Gain> stats = new EnumMap<>(Stat.class);
        for (Stat stat : Stat.values()) {
            Fields gain = Fields.of(given.get(stat.id()), given.at(stat.id()));
            stats.put(stat, new Gain(gain.number("per_level", 0, 1000), gain.number("per_point", 0, 1000)));
            gain.end();
        }
        given.end();
        fields.end();
        return new GrowthTable(experience, points, skillPoints, stats);
    }

    int maxLevel() {
        return experience.size() + 1;
    }

    /** To get past this level; 0 if there is nothing past it. */
    int needed(int level) {
        return level >= maxLevel() ? 0 : experience.get(level - 1);
    }

    Gain gain(Stat stat) {
        return stats.getOrDefault(stat, Gain.NONE);
    }

    double bonus(GrowthState state, Stat stat) {
        Gain gain = gain(stat);
        return (state.level() - 1) * gain.perLevel() + state.spent(stat) * gain.perPoint();
    }

    /** Never below 0, even if a changed file gives fewer than were spent. */
    int points(GrowthState state) {
        return Math.max(0, (state.level() - 1) * pointsPerLevel - state.spent().values().stream().mapToInt(Integer::intValue).sum());
    }

    /** With so much more experience, over as many levels as it is enough for. At the highest level it leads nowhere and is not kept. */
    GrowthState gain(GrowthState state, int amount) {
        int level = state.level();
        long experience = (long) state.experience() + amount;
        while (needed(level) > 0 && experience >= needed(level)) experience -= needed(level++);
        return new GrowthState(level, needed(level) == 0 ? 0 : (int) experience, state.spent());
    }
}
