package dev.itzgamesgd.rpgmod.combat.skill;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.combat.fight.GroundField;
import dev.itzgamesgd.rpgmod.combat.fight.Lasting;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/**
 * One thing a skill does, from tick {@code at} of the cast for {@code ticks} ticks. A skill is a list of them, so a
 * different one, for example of a rune, is another file and seldom another part.
 */
sealed interface SkillPart {
    /** Those that are over as soon as they begin, or say themselves how long they last. */
    Set<String> MOMENTS = Set.of("sound", "cut", "slam", "show", "fire", "field", "charge");

    int at();

    int ticks();

    /** Carries the player straight ahead, evenly over the ticks, or as many degrees to the right of that: with 180 back (decision 0103). */
    record Dash(int at, int ticks, double distance, double turned) implements SkillPart {
    }

    /**
     * A leap at the enemy the player looks at, or a shorter one straight ahead (decision 0101).
     *
     * @param distance at most this far; it ends an arm's length before the enemy
     * @param height   of its middle
     * @param aside    so far to the right of the enemy it ends, or to the left below 0 (decision 0103)
     */
    record Leap(int at, int ticks, double distance, double height, double aside) implements SkillPart {
        /** How high it is after this many ticks. */
        double height(int tick) {
            double off = 2.0 * tick / ticks - 1;
            return height * (1 - off * off);
        }
    }

    /**
     * Hits every enemy in the area once, however long it lasts.
     *
     * @param most      at most so many of them: whom a leap was at first, then whoever is nearest
     * @param damage    times the player's attack
     * @param knockback on top of what every blow does
     * @param marks     what else happens to whoever is hit
     */
    record Strike(int at, int ticks, SkillArea area, int most, double damage, double knockback, List<SkillMark> marks) implements SkillPart {
    }

    /**
     * Flies off to where the player looks as it begins, up to a wall, and hits every enemy in its way once.
     *
     * @param width    from one of its ends to the other
     * @param ways     how many fly at once, nobody being hit by two of them, and {@code apart} by how many degrees they part
     * @param leans    how far those at the sides are turned on their edges, in degrees, the middle one standing upright; 0 if all lie flat
     * @param particle what it leaves behind, if anything
     * @param color    of its light
     * @param look     the name of its picture (decision 0102), or empty if it is only light
     */
    record Wave(int at, int ticks, double distance, double width, int ways, double apart, double leans, double damage, double knockback, List<SkillMark> marks, Optional<Identifier> particle, int color, String look) implements SkillPart {
        /** How many degrees the one with this number turns away from the middle. */
        double turned(int way) {
            return (way - (ways - 1) / 2.0) * apart;
        }

        double leaning(int way) {
            return leans == 0 ? 0 : turned(way) == 0 ? 90 : Math.copySign(leans, turned(way));
        }
    }

    /**
     * Something stays on the ground where the skill has been cast, long after it is over: fire (decision 0102), ice or mist, or a
     * whirlwind that goes along with the player (decision 0103).
     *
     * @param look    one of {@link GroundField}, or of {@link Lasting} if it {@code follows} the player
     * @param lasts   how many ticks
     * @param every   after so many ticks everyone in it is touched again
     * @param damage  each time, times the player's attack
     * @param marks   what else happens to them each time
     * @param spreads what everyone in it takes when the player hits one of them, times their attack
     * @param speed   by which part the player is faster while they are in it
     */
    record Field(int at, String look, int lasts, SkillArea area, int every, double damage, List<SkillMark> marks, double spreads, boolean follows, double speed) implements SkillPart {
        /** Fire touches them this often if nothing else is said. */
        private static final int EVERY = 10;

        @Override
        public int ticks() {
            return 1;
        }

        /** Against one enemy who stays in it to the end. */
        double all() {
            return damage * (lasts / every);
        }

        /** Or it is only there to be seen. */
        boolean does() {
            return damage > 0 || spreads > 0 || speed > 0 || !marks.isEmpty();
        }
    }

    /**
     * Draws enemies to one spot, every tick (decision 0103). A boss stays where it is.
     *
     * @param area  around the player, or around that spot if the player {@code aims}
     * @param ahead how far before the player the spot is; if they aim it is where they look, at most this far
     * @param speed how fast they come, in blocks each tick
     */
    record Pull(int at, int ticks, SkillArea area, double ahead, double speed, boolean aims, int color, String look) implements SkillPart {
    }

    /**
     * Up into the air, and slowly down again (decision 0103). It is over when the player is back on the ground, and so is the skill.
     *
     * @param ticks at most
     * @param slow  by which part they fall slower than usual
     */
    record Rise(int at, int ticks, double height, double slow) implements SkillPart {
    }

    /**
     * Straight to where the player looks, until they meet the ground, a wall or an enemy (decision 0103). What comes after it in the
     * skill comes then.
     *
     * @param ticks at most
     * @param speed in blocks each tick
     */
    record Dive(int at, int ticks, double speed) implements SkillPart {
    }

    /**
     * The next blows of the sword itself are stronger (decision 0102).
     *
     * @param blows   how many, if they come within {@code seconds}
     * @param damage  on top of each, times the player's attack
     * @param grows   by which part of that it is more with every further blow at the same enemy
     * @param marks   what else happens to whoever is hit
     */
    record Charge(int at, int blows, int seconds, double damage, double grows, List<SkillMark> marks) implements SkillPart {
        @Override
        public int ticks() {
            return 1;
        }

        double damage(int row) {
            return damage * (1 + grows * row);
        }

        /** All of them at one enemy. */
        double all() {
            double sum = 0;
            for (int row = 0; row < blows; row++) sum += damage(row);
            return sum;
        }
    }

    /**
     * Something that is only seen (decision 0102).
     *
     * @param count how many of it there are
     * @param angle how wide it opens ahead of the player, in degrees, or all around
     */
    record Show(int at, Kind kind, double reach, int count, double angle, int color, String look) implements SkillPart {
        enum Kind {
            /** A blade thrust straight ahead. */
            THRUST,
            /** Fire that runs around the player. */
            WHIRL,
            /** Streaks beside a player who shoots ahead. */
            RUSH,
            /** The air bursts apart around the blade that is thrust. */
            PIERCE,
            /** The ground breaks open from the player to all sides, or lightning runs out over it. */
            GROUND,
            /** Fire shoots up out of it. */
            PILLARS,
            /** Lightning leaps from the player to all sides. */
            BOLTS,
            /** Ice shoots up out of the ground, in rings one after the other (decision 0103, as all that follow). */
            SPIKES,
            /** Cold blown over the ground ahead. */
            BREATH,
            /** Wind that goes up around the player. */
            GALE;

            static Optional<Kind> of(String name) {
                return Stream.of(values()).filter(kind -> kind.name().toLowerCase(Locale.ROOT).equals(name)).findFirst();
            }
        }

        @Override
        public int ticks() {
            return 1;
        }
    }

    /**
     * A great sword out of the sky (decision 0101). It falls for these ticks and hits every enemy around where it lands.
     *
     * @param ahead how far from the player it lands
     * @param reach around it
     * @param item  the model of the sword, and {@code size} how many times as large it is
     * @param color of its light
     */
    record Drop(int at, int ticks, double ahead, double reach, double damage, double knockback, Identifier item, double size, int color) implements SkillPart {
    }

    /** Something heavy meets the ground ahead of the player. It only shows it, and with no color only that the ground flies up. */
    record Slam(int at, double ahead, double reach, int color) implements SkillPart {
        @Override
        public int ticks() {
            return 1;
        }
    }

    /**
     * How the body and the weapon go through it, instead of the game's own swing (decision 0101).
     *
     * @param strikes the ticks of the cast at which the weapon lands
     */
    record Motion(int at, int ticks, SkillMotion.Kind kind, List<Integer> strikes) implements SkillPart {
        /** The last time. */
        int strike() {
            return strikes.getLast();
        }
    }

    /** Particles along the edge of an area, every tick. */
    record Look(int at, int ticks, SkillArea area, Identifier particle, int count, double height) implements SkillPart {
        Optional<ParticleOptions> options() {
            return simple(particle);
        }
    }

    /**
     * A crescent of light that runs through an area as the blade does (decision 0082).
     *
     * @param tilt how far it leans to the side, in degrees; below 0 it goes from the left to the right
     * @param look the name of its picture (decision 0087), or empty if it is only light; {@code wide_slash} is the one that takes on the player's rune
     */
    record Cut(int at, SkillArea area, double tilt, int color, String look) implements SkillPart {
        boolean wide() {
            return look.equals("wide_slash");
        }

        @Override
        public int ticks() {
            return 1;
        }
    }

    record Sound(int at, Identifier sound, double volume, double pitch) implements SkillPart {
        @Override
        public int ticks() {
            return 1;
        }

        Optional<SoundEvent> event() {
            return BuiltInRegistries.SOUND_EVENT.getOptional(sound);
        }
    }

    /** Only particles that need nothing further, such as a color. */
    static Optional<ParticleOptions> simple(Identifier particle) {
        return BuiltInRegistries.PARTICLE_TYPE.getOptional(particle).map(type -> type instanceof ParticleOptions simple ? simple : null);
    }

    static SkillPart parse(Fields fields) {
        String type = fields.text("type");
        int at = fields.has("at") ? fields.whole("at", 0, 200) : 0;
        int ticks = !MOMENTS.contains(type) && fields.has("ticks") ? fields.whole("ticks", 1, 200) : 1;
        SkillPart part = switch (type) {
            case "dash" -> new Dash(at, ticks, fields.number("distance", 0.5, 20), or(fields, "turned", -180, 180, 0));
            case "leap" -> new Leap(at, ticks, fields.number("distance", 0.5, 12), fields.number("height", 0, 6), or(fields, "aside", -4, 4, 0));
            case "strike" -> new Strike(at, ticks, area(fields), fields.has("most") ? fields.whole("most", 1, 100) : Integer.MAX_VALUE, fields.number("damage", 0, 100), fields.has("knockback") ? fields.number("knockback", 0, 5) : 0, SkillMark.all(fields));
            case "wave" -> new Wave(at, ticks, fields.number("distance", 1, 40), fields.number("width", 0.2, 10), fields.has("ways") ? fields.whole("ways", 1, 9) : 1,
                    fields.has("apart") ? fields.number("apart", 1, 90) : 0, or(fields, "leans", 0, 90, 0), fields.number("damage", 0, 100), fields.has("knockback") ? fields.number("knockback", 0, 5) : 0, SkillMark.all(fields),
                    fields.optionalText("particle").map(Identifier::parse), color(fields), fields.optionalText("look").orElse(""));
            case "fire", "field" -> new Field(at, type.equals("fire") ? GroundField.FIRE : field(fields), fields.whole("lasts", 1, 1200), area(fields), fields.has("every") ? fields.whole("every", 1, 200) : Field.EVERY,
                    or(fields, "damage", 0, 100, 0), SkillMark.all(fields), or(fields, "spreads", 0, 100, 0), fields.has("follows") && fields.truth("follows"), or(fields, "speed", 0, 2, 0));
            case "pull" -> new Pull(at, ticks, area(fields), fields.number("ahead", 0, 24), fields.number("speed", 0.01, 3), fields.has("aims") && fields.truth("aims"), color(fields), fields.optionalText("look").orElse(""));
            case "rise" -> new Rise(at, ticks, fields.number("height", 0.5, 10), fields.number("slow", 0, 0.95));
            case "dive" -> new Dive(at, ticks, fields.number("speed", 0.2, 3));
            case "charge" -> new Charge(at, fields.whole("blows", 1, 100), fields.whole("seconds", 1, 120), fields.number("damage", 0, 100), fields.has("grows") ? fields.number("grows", 0, 10) : 0, SkillMark.all(fields));
            case "show" -> new Show(at, show(fields), fields.number("reach", 0.1, 32), fields.has("count") ? fields.whole("count", 1, 100) : 1, or(fields, "angle", 1, 360, 360), color(fields), fields.optionalText("look").orElse(""));
            case "drop" -> new Drop(at, ticks, fields.number("ahead", 0, 16), fields.number("reach", 0.5, 32), fields.number("damage", 0, 100),
                    fields.has("knockback") ? fields.number("knockback", 0, 5) : 0, Identifier.parse(fields.text("item")), fields.number("size", 0.1, 16), color(fields));
            case "slam" -> new Slam(at, fields.number("ahead", 0, 16), fields.number("reach", 0.5, 16), fields.has("color") ? color(fields) : 0);
            case "motion" -> new Motion(at, ticks, kind(fields), strikes(fields));
            case "look" -> new Look(at, ticks, area(fields), Identifier.parse(fields.text("particle")), fields.whole("count", 1, 100),
                    fields.has("height") ? fields.number("height", 0, 5) : 1);
            case "cut" -> new Cut(at, area(fields), fields.has("tilt") ? fields.number("tilt", -90, 90) : 0, color(fields), fields.optionalText("look").orElse(""));
            case "sound" -> new Sound(at, Identifier.parse(fields.text("sound")), fields.number("volume", 0, 4), fields.number("pitch", 0.5, 2));
            default -> throw new IllegalArgumentException(fields.at("type") + " must be dash, leap, rise, dive, pull, strike, wave, fire, field, charge, drop, slam, motion, show, look, cut or sound, not " + type);
        };
        fields.end();
        return part;
    }

    private static double or(Fields fields, String name, double least, double most, double without) {
        return fields.has(name) ? fields.number(name, least, most) : without;
    }

    private static String field(Fields fields) {
        String look = fields.text("look");
        if (!Set.of(GroundField.FIRE, GroundField.ICE, GroundField.MIST, Lasting.GALE).contains(look)) throw new IllegalArgumentException(fields.at("look") + " must be fire, ice, mist or gale, not " + look);
        return look;
    }

    private static SkillMotion.Kind kind(Fields fields) {
        String name = fields.text("name");
        return SkillMotion.Kind.of(name).orElseThrow(() -> new IllegalArgumentException(fields.at("name") + " is no motion: " + name));
    }

    private static int color(Fields fields) {
        String text = fields.text("color");
        if (!text.matches("#[0-9A-Fa-f]{6}")) throw new IllegalArgumentException(fields.at("color") + " must be a color such as #FF8A3C, not " + text);
        return Integer.parseInt(text.substring(1), 16);
    }

    private static Show.Kind show(Fields fields) {
        String name = fields.text("name");
        return Show.Kind.of(name).orElseThrow(() -> new IllegalArgumentException(fields.at("name") + " is nothing to show: " + name));
    }

    /** One tick, or several, each after the last. */
    private static List<Integer> strikes(Fields fields) {
        if (fields.has("strike")) return List.of(fields.whole("strike", 1, 200));
        List<Integer> strikes = fields.list("strikes").stream().map(JsonElement::getAsInt).toList();
        for (int i = 0; i < strikes.size(); i++) {
            if (strikes.get(i) <= (i == 0 ? 0 : strikes.get(i - 1)) || strikes.get(i) > 200) throw new IllegalArgumentException(fields.at("strikes") + " must be ticks from 1 to 200, each after the last");
        }
        return strikes;
    }

    private static SkillArea area(Fields fields) {
        return new SkillArea(fields.number("reach", 0.1, 32), fields.number("angle", 1, 360));
    }

    /** Reports names the game does not know. */
    default void check(Consumer<String> problem) {
        if (this instanceof Look look && look.options().isEmpty()) problem.accept("shows unknown particle " + look.particle());
        if (this instanceof Wave wave) wave.particle().filter(particle -> simple(particle).isEmpty()).ifPresent(particle -> problem.accept("shows unknown particle " + particle));
        if (this instanceof Sound sound && sound.event().isEmpty()) problem.accept("plays unknown sound " + sound.sound());
    }
}
