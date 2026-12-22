package dev.itzgamesgd.rpgmod.combat.e1;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything that happened in one E1 run, and the numbers the pass criteria need. Plain Java.
 *
 * <ul>
 *   <li>Criterion 1 (kill in 2-5 min) and 4 (run 3 faster than run 1): {@link Summary#fightSeconds()}, from the
 *       end of the countdown to the kill.</li>
 *   <li>Criterion 2 (no basic-attack-only stretch over 20 s): {@link Summary#longestBasicOnlySeconds()}, the
 *       longest span from a basic attack to a later basic attack with no skill, dodge, parry press or counter
 *       strike in between.</li>
 *   <li>Criterion 3 (can name what hit them): every elite attack that reached the player, with its pattern and
 *       outcome, in order, so the player's answers can be checked against it.</li>
 * </ul>
 */
public final class RunLog {
    public enum Kind {
        BASIC, COUNTER, SKILL, DODGE, PARRY_PRESS, ELITE_ATTACK, DEFENSE, GROGGY, END;

        /** Player actions that break a basic-attack-only stretch. */
        boolean breaksBasicStretch() {
            return this == COUNTER || this == SKILL || this == DODGE || this == PARRY_PRESS;
        }
    }

    public enum Outcome { KILL, DEATH, ABORTED }

    /** One event. {@code detail} is an id (hit number, skill, pattern or pattern:outcome). */
    public record Event(int tick, Kind kind, String detail, double value) {
    }

    public record Summary(Outcome outcome, double fightSeconds, double longestBasicOnlySeconds, int basicAttacks,
            int skillsUsed, int dodges, int parryPresses, int parries, int perfectDodges, int counters, int groggies,
            Map<String, Integer> hitsByPattern, String deathCause, double damageDealt, double damageTaken) {
        public int hitsTaken() {
            return hitsByPattern.values().stream().mapToInt(Integer::intValue).sum();
        }
    }

    private final int fightStartTick;
    private final List<Event> events = new ArrayList<>();
    private Outcome outcome;
    private int endTick;
    private String deathCause = "";

    public RunLog(int fightStartTick) {
        this.fightStartTick = fightStartTick;
    }

    public void add(int tick, Kind kind, String detail, double value) {
        if (outcome == null) {
            events.add(new Event(tick, kind, detail, value));
        }
    }

    public void end(int tick, Outcome result, String cause) {
        if (outcome != null) {
            return;
        }
        add(tick, Kind.END, result.name().toLowerCase(java.util.Locale.ROOT), 0);
        outcome = result;
        endTick = tick;
        deathCause = cause == null ? "" : cause;
    }

    public boolean ended() {
        return outcome != null;
    }

    public List<Event> events() {
        return List.copyOf(events);
    }

    public Summary summarize() {
        int basics = 0;
        int skills = 0;
        int dodges = 0;
        int parryPresses = 0;
        int parries = 0;
        int perfect = 0;
        int counters = 0;
        int groggies = 0;
        double dealt = 0;
        double taken = 0;
        Map<String, Integer> hits = new LinkedHashMap<>();
        int longest = 0;
        int firstBasic = -1;
        int lastBasic = -1;
        for (Event e : events) {
            switch (e.kind()) {
                case BASIC -> {
                    basics++;
                    dealt += e.value();
                }
                case COUNTER -> {
                    counters++;
                    dealt += e.value();
                }
                case SKILL -> {
                    skills++;
                    dealt += e.value();
                }
                case DODGE -> dodges++;
                case PARRY_PRESS -> parryPresses++;
                case GROGGY -> groggies++;
                case DEFENSE -> {
                    String[] parts = e.detail().split(":", 2);
                    String result = parts.length > 1 ? parts[1] : "";
                    switch (result) {
                        case "hit" -> {
                            hits.merge(parts[0], 1, Integer::sum);
                            taken += e.value();
                        }
                        case "parried" -> parries++;
                        case "perfect_dodge" -> perfect++;
                        default -> {
                        }
                    }
                }
                default -> {
                }
            }
            if (e.kind() == Kind.BASIC) {
                if (firstBasic < 0) {
                    firstBasic = e.tick();
                }
                lastBasic = e.tick();
            } else if (e.kind().breaksBasicStretch()) {
                if (firstBasic >= 0) {
                    longest = Math.max(longest, lastBasic - firstBasic);
                }
                firstBasic = -1;
            }
        }
        if (firstBasic >= 0) {
            longest = Math.max(longest, lastBasic - firstBasic);
        }
        int end = outcome == null ? (events.isEmpty() ? fightStartTick : events.getLast().tick()) : endTick;
        return new Summary(outcome == null ? Outcome.ABORTED : outcome, seconds(end - fightStartTick), seconds(longest),
                basics, skills, dodges, parryPresses, parries, perfect, counters, groggies, Map.copyOf(hits),
                deathCause, dealt, taken);
    }

    /** The whole run as JSON, for the per-run log file. */
    public JsonObject toJson(String styleId, int runNumber, String startedAt) {
        Summary s = summarize();
        JsonObject root = new JsonObject();
        root.addProperty("experiment", "E1");
        root.addProperty("style", styleId);
        root.addProperty("run", runNumber);
        root.addProperty("started_at", startedAt);
        root.addProperty("outcome", s.outcome().name().toLowerCase(java.util.Locale.ROOT));
        root.addProperty("fight_seconds", round(s.fightSeconds()));
        root.addProperty("longest_basic_only_seconds", round(s.longestBasicOnlySeconds()));
        root.addProperty("death_cause", s.deathCause());
        JsonObject hits = new JsonObject();
        s.hitsByPattern().forEach(hits::addProperty);
        root.add("hits_taken_by_pattern", hits);
        JsonObject counts = new JsonObject();
        counts.addProperty("basic_attacks", s.basicAttacks());
        counts.addProperty("skills_used", s.skillsUsed());
        counts.addProperty("dodges", s.dodges());
        counts.addProperty("parry_presses", s.parryPresses());
        counts.addProperty("parries", s.parries());
        counts.addProperty("perfect_dodges", s.perfectDodges());
        counts.addProperty("counters", s.counters());
        counts.addProperty("groggies", s.groggies());
        counts.addProperty("damage_dealt", round(s.damageDealt()));
        counts.addProperty("damage_taken", round(s.damageTaken()));
        root.add("counts", counts);
        JsonArray list = new JsonArray();
        for (Event e : events) {
            JsonObject o = new JsonObject();
            o.addProperty("t", round(seconds(e.tick() - fightStartTick)));
            o.addProperty("kind", e.kind().name().toLowerCase(java.util.Locale.ROOT));
            o.addProperty("detail", e.detail());
            if (e.value() != 0) {
                o.addProperty("value", round(e.value()));
            }
            list.add(o);
        }
        root.add("events", list);
        return root;
    }

    static double seconds(int ticks) {
        return ticks / 20.0;
    }

    static double round(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
