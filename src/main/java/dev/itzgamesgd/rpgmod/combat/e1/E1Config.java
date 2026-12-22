package dev.itzgamesgd.rpgmod.combat.e1;

import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Everything E1 reads from {@code data/rpgmod/combat/e1/}: {@code settings.json}, every {@code styles/*.json}
 * and every {@code elites/*.json}. Plain Java so it can be unit-tested; the game side only supplies the parsed
 * JSON (see {@link E1Data}).
 */
public record E1Config(Settings settings, Map<String, Style> styles, Map<String, Elite> elites) {
    public static final int SKILL_COUNT = 3;
    /** The player's half width for hit checks, in blocks. */
    public static final double PLAYER_RADIUS = 0.3;

    public Optional<Style> style(String id) {
        return Optional.ofNullable(styles.get(id));
    }

    public Elite elite() {
        return elites.get(settings.elite());
    }

    /** Parses and cross-checks the files. Throws with every problem listed when anything is wrong. */
    public static E1Config parse(JsonElement settingsJson, Map<String, JsonElement> styleJson,
            Map<String, JsonElement> eliteJson) {
        List<String> errors = new ArrayList<>();
        Settings settings = Settings.parse(JsonFields.of(settingsJson, "settings", errors));
        Map<String, Style> styles = new LinkedHashMap<>();
        styleJson.forEach((id, json) -> styles.put(id, Style.parse(JsonFields.of(json, "styles/" + id, errors))));
        Map<String, Elite> elites = new LinkedHashMap<>();
        eliteJson.forEach((id, json) -> elites.put(id, Elite.parse(JsonFields.of(json, "elites/" + id, errors))));
        if (styles.isEmpty()) {
            errors.add("styles: at least one style file is required");
        }
        if (!styles.containsKey(settings.defaultStyle())) {
            errors.add("settings.default_style: no style named '" + settings.defaultStyle() + "' (have " + styles.keySet() + ")");
        }
        if (!elites.containsKey(settings.elite())) {
            errors.add("settings.elite: no elite named '" + settings.elite() + "' (have " + elites.keySet() + ")");
        }
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("E1 data is invalid:\n  " + String.join("\n  ", errors));
        }
        return new E1Config(settings, Map.copyOf(styles), Map.copyOf(elites));
    }

    public record Settings(String defaultStyle, String elite, String weaponItem, int arenaRadius, int countdownTicks,
            Combo combo, Dodge dodge, List<Skill> skills) {
        /** How far south (player) and north (elite) of the arena center each side starts. */
        public double startGap() {
            return Math.min(6.0, arenaRadius - 3.0);
        }

        /** Distance between the player and the elite when a run starts. */
        public double startDistance() {
            return 2 * startGap();
        }

        static Settings parse(JsonFields f) {
            String defaultStyle = f.string("default_style");
            String elite = f.string("elite");
            String weapon = f.string("weapon_item");
            int radius = f.ticks("arena_radius", 6, 40);
            int countdown = f.ticks("countdown_ticks", 0, 400);
            Combo combo = Combo.parse(f.object("combo"));
            Dodge dodge = Dodge.parse(f.object("dodge"));
            List<Skill> skills = new ArrayList<>();
            Set<String> ids = new HashSet<>();
            var array = f.array("skills");
            for (int i = 0; i < array.size(); i++) {
                Skill skill = Skill.parse(JsonFields.of(array.get(i), f.path() + ".skills[" + i + "]", f.errors()));
                if (!ids.add(skill.id())) {
                    f.error("skill id '" + skill.id() + "' appears twice");
                }
                skills.add(skill);
            }
            if (skills.size() != SKILL_COUNT) {
                f.error("skills: E1 uses exactly " + SKILL_COUNT + " skills, found " + skills.size());
            }
            return new Settings(defaultStyle, elite, weapon, radius, countdown, combo, dodge, List.copyOf(skills));
        }
    }

    /** Basic attack chain: hit i deals {@code hits[i]}; presses closer than the interval are ignored. */
    public record Combo(List<Double> hits, int minIntervalTicks, int resetAfterTicks) {
        static Combo parse(JsonFields f) {
            List<Double> hits = new ArrayList<>();
            var array = f.array("hits");
            for (int i = 0; i < array.size(); i++) {
                hits.add(JsonFields.of(array.get(i), f.path() + ".hits[" + i + "]", f.errors()).number("damage", 0, 200));
            }
            if (hits.isEmpty()) {
                f.error("hits: at least one hit is required");
            }
            int interval = f.ticks("min_interval_ticks", 1, 40);
            int reset = f.ticks("reset_after_ticks", 1, 100);
            if (reset <= interval) {
                f.error("reset_after_ticks must be longer than min_interval_ticks");
            }
            return new Combo(List.copyOf(hits), interval, reset);
        }
    }

    /** {@code distance} blocks covered evenly over {@code travelTicks} ticks. */
    public record Dodge(double distance, int travelTicks, int invulnerableTicks, int cooldownTicks) {
        static Dodge parse(JsonFields f) {
            return new Dodge(f.number("distance", 0, 8), f.ticks("travel_ticks", 1, 10),
                    f.ticks("invulnerable_ticks", 0, 40), f.ticks("cooldown_ticks", 0, 200));
        }
    }

    public enum SkillShape { DASH, CIRCLE, CONE }

    public record Skill(String id, String name, SkillShape shape, double damage, int cooldownTicks, int windupTicks,
            double range, double width, double halfAngleDegrees, double dashDistance, int dashTicks, String particle, String sound) {
        static Skill parse(JsonFields f) {
            String shapeName = f.string("shape");
            SkillShape shape = switch (shapeName) {
                case "dash" -> SkillShape.DASH;
                case "circle" -> SkillShape.CIRCLE;
                case "cone" -> SkillShape.CONE;
                default -> {
                    f.error("shape must be dash, circle or cone, not '" + shapeName + "'");
                    yield SkillShape.CIRCLE;
                }
            };
            return new Skill(f.string("id"), f.string("name"), shape, f.number("damage", 0, 500),
                    f.ticks("cooldown_ticks", 0, 2400), f.ticks("windup_ticks", 0, 100), f.number("range", 0.5, 16),
                    f.number("width", 0.2, 8, 1.0), f.number("half_angle_degrees", 5, 180, 60),
                    f.number("dash_distance", 0, 8, 0), f.ticks("dash_ticks", 1, 10, 4), f.string("particle"), f.string("sound"));
        }
    }

    public enum Defense { PARRY, DODGE_COUNTER }

    /**
     * One of the two styles. Exactly one of {@code parry}/{@code groggy} (for {@link Defense#PARRY}) or
     * {@code perfectDodge}/{@code counter} (for {@link Defense#DODGE_COUNTER}) is set; the other pair is null.
     */
    public record Style(String name, Defense defense, Parry parry, Groggy groggy, PerfectDodge perfectDodge,
            Counter counter) {
        static Style parse(JsonFields f) {
            String name = f.string("name");
            String defense = f.string("defense");
            return switch (defense) {
                case "parry" -> new Style(name, Defense.PARRY, Parry.parse(f.object("parry")),
                        Groggy.parse(f.object("groggy")), null, null);
                case "dodge_counter" -> new Style(name, Defense.DODGE_COUNTER, null, null,
                        PerfectDodge.parse(f.object("perfect_dodge")), Counter.parse(f.object("counter")));
                default -> {
                    f.error("defense must be parry or dodge_counter, not '" + defense + "'");
                    yield new Style(name, Defense.PARRY, new Parry(1, 0, 0), new Groggy(1, 0, 1), null, null);
                }
            };
        }
    }

    public record Parry(int windowTicks, int missCooldownTicks, double staggerPerParry) {
        static Parry parse(JsonFields f) {
            return new Parry(f.ticks("window_ticks", 1, 40), f.ticks("miss_cooldown_ticks", 0, 200),
                    f.number("stagger_per_parry", 0, 1000));
        }
    }

    public record Groggy(double staggerMax, int durationTicks, double damageTakenMultiplier) {
        static Groggy parse(JsonFields f) {
            return new Groggy(f.number("stagger_max", 1, 1000), f.ticks("duration_ticks", 1, 400),
                    f.number("damage_taken_multiplier", 1, 10));
        }
    }

    public record PerfectDodge(int windowTicks) {
        static PerfectDodge parse(JsonFields f) {
            return new PerfectDodge(f.ticks("window_ticks", 1, 40));
        }
    }

    public record Counter(int windowTicks, double damage, int stunTicks) {
        static Counter parse(JsonFields f) {
            return new Counter(f.ticks("window_ticks", 1, 200), f.number("damage", 0, 500), f.ticks("stun_ticks", 0, 200));
        }
    }

    public record Elite(String name, String entity, String heldItem, double maxHealth, double moveSpeed,
            int idleTicksMin, int idleTicksMax, List<Pattern> patterns) {
        /** Minecraft caps a mob's max health attribute here. */
        public static final double MOB_HEALTH_CAP = 1024.0;

        /** The health the mob itself gets: {@code max_health}, or the cap when the elite is tougher than that. */
        public double mobHealth() {
            return Math.min(maxHealth, MOB_HEALTH_CAP);
        }

        /**
         * What a hit is multiplied by before it reaches the mob, so an elite above the cap still takes exactly
         * {@code max_health} worth of hits: 1.0 up to the cap, below 1.0 past it.
         */
        public double damageScale() {
            return mobHealth() / maxHealth;
        }

        static Elite parse(JsonFields f) {
            String name = f.string("name");
            String entity = f.string("entity");
            String held = f.string("held_item", "minecraft:air");
            double health = f.number("max_health", 1, 100_000);
            double speed = f.number("move_speed", 0, 1);
            int idleMin = f.ticks("idle_ticks_min", 0, 200);
            int idleMax = f.ticks("idle_ticks_max", 0, 200);
            if (idleMax < idleMin) {
                f.error("idle_ticks_max must be at least idle_ticks_min");
            }
            List<Pattern> patterns = new ArrayList<>();
            Set<String> ids = new HashSet<>();
            var array = f.array("patterns");
            for (int i = 0; i < array.size(); i++) {
                Pattern p = Pattern.parse(JsonFields.of(array.get(i), f.path() + ".patterns[" + i + "]", f.errors()));
                if (!ids.add(p.id())) {
                    f.error("pattern id '" + p.id() + "' appears twice");
                }
                patterns.add(p);
            }
            if (patterns.isEmpty()) {
                f.error("patterns: at least one pattern is required");
            }
            return new Elite(name, entity, held, health, speed, idleMin, idleMax, List.copyOf(patterns));
        }

        public Optional<Pattern> pattern(String id) {
            return patterns.stream().filter(p -> p.id().equals(id)).findFirst();
        }
    }

    public enum ShapeType { LINE, CIRCLE }

    /** Where an attack lands, relative to the elite: a box ahead of it, or a circle {@code offset} ahead. */
    public record AttackShape(ShapeType type, double length, double halfWidth, double offset, double radius) {
        static AttackShape parse(JsonFields f) {
            String type = f.string("type");
            return switch (type) {
                case "line" -> new AttackShape(ShapeType.LINE, f.number("length", 0.2, 16), f.number("half_width", 0.1, 8), 0, 0);
                case "circle" -> new AttackShape(ShapeType.CIRCLE, 0, 0, f.number("offset", 0, 8), f.number("radius", 0.2, 10));
                default -> {
                    f.error("type must be line or circle, not '" + type + "'");
                    yield new AttackShape(ShapeType.CIRCLE, 0, 0, 0, 1);
                }
            };
        }
    }

    public record Telegraph(String particle, String sound, double pitch) {
        static Telegraph parse(JsonFields f) {
            return new Telegraph(f.string("particle"), f.string("sound"), f.number("pitch", 0.5, 2, 1));
        }
    }

    /**
     * One elite attack: {@code telegraphTicks} of warning, then {@code activeTicks} during which it can hit (the
     * first active tick is the hit frame of a single-hit attack), then {@code recoveryTicks} of opening.
     */
    public record Pattern(String id, String name, int weight, double minRange, double maxRange, int telegraphTicks,
            int activeTicks, int recoveryTicks, double damage, boolean parryable, AttackShape shape, double moveSpeed,
            Telegraph telegraph) {
        static Pattern parse(JsonFields f) {
            Pattern p = new Pattern(f.string("id"), f.string("name"), f.ticks("weight", 1, 100),
                    f.number("min_range", 0, 32), f.number("max_range", 0, 32), f.ticks("telegraph_ticks", 1, 100),
                    f.ticks("active_ticks", 1, 100), f.ticks("recovery_ticks", 0, 200), f.number("damage", 0, 100),
                    f.bool("parryable", true), AttackShape.parse(f.object("shape")), f.number("move_speed", 0, 2, 0),
                    Telegraph.parse(f.object("telegraph")));
            if (p.maxRange() < p.minRange()) {
                f.error("max_range must be at least min_range");
            }
            if (p.maxRange() > p.reach() + PLAYER_RADIUS + 1e-9) {
                f.error(String.format(java.util.Locale.ROOT,
                        "max_range %.2f is beyond what the pattern can hit (%.2f): a player standing there is never hit",
                        p.maxRange(), p.reach() + PLAYER_RADIUS));
            }
            return p;
        }

        /** How far ahead of where the attack starts the shape can reach, counting the elite's travel while active. */
        public double reach() {
            double travel = activeTicks * moveSpeed;
            return travel + switch (shape.type()) {
                case LINE -> shape.length();
                case CIRCLE -> shape.offset() + shape.radius();
            };
        }
    }
}
