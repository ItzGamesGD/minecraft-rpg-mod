package dev.itzgamesgd.rpgmod.combat.skill;

import com.google.gson.JsonElement;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/**
 * One thing a skill does, from tick {@code at} of the cast for {@code ticks} ticks. A skill is a list of them, so a
 * different one, for example of a rune, is another file and seldom another part.
 */
sealed interface SkillPart {
    int at();

    int ticks();

    /** Carries the player straight ahead, evenly over the ticks. */
    record Dash(int at, int ticks, double distance) implements SkillPart {
    }

    /**
     * A leap at the enemy the player looks at, or a shorter one straight ahead (decision 0101).
     *
     * @param distance at most this far; it ends an arm's length before the enemy
     * @param height   of its middle
     */
    record Leap(int at, int ticks, double distance, double height) implements SkillPart {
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
        /** Against one enemy, with everything that comes after the blow. */
        double all() {
            return damage + marks.stream().mapToDouble(m -> m instanceof SkillMark.Burn burn ? burn.damage() * burn.seconds() : 0).sum();
        }
    }

    /**
     * Flies off to where the player looks as it begins, up to a wall, and hits every enemy in its way once.
     *
     * @param width from one of its ends to the other
     * @param color of its light
     */
    record Wave(int at, int ticks, double distance, double width, double damage, double knockback, Identifier particle, int color) implements SkillPart {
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

    /** Something heavy meets the ground ahead of the player. It only shows it. */
    record Slam(int at, double ahead, double reach, int color) implements SkillPart {
        @Override
        public int ticks() {
            return 1;
        }
    }

    /**
     * How the body and the weapon go through it, instead of the game's own swing (decision 0101).
     *
     * @param strike the tick of the cast at which the weapon lands
     */
    record Motion(int at, int ticks, SkillMotion.Kind kind, int strike) implements SkillPart {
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
        int ticks = !type.equals("sound") && !type.equals("cut") && !type.equals("slam") && fields.has("ticks") ? fields.whole("ticks", 1, 200) : 1;
        SkillPart part = switch (type) {
            case "dash" -> new Dash(at, ticks, fields.number("distance", 0.5, 20));
            case "leap" -> new Leap(at, ticks, fields.number("distance", 0.5, 12), fields.number("height", 0, 6));
            case "strike" -> new Strike(at, ticks, area(fields), fields.has("most") ? fields.whole("most", 1, 100) : Integer.MAX_VALUE, fields.number("damage", 0, 100), fields.has("knockback") ? fields.number("knockback", 0, 5) : 0, marks(fields));
            case "wave" -> new Wave(at, ticks, fields.number("distance", 1, 40), fields.number("width", 0.2, 10), fields.number("damage", 0, 100),
                    fields.has("knockback") ? fields.number("knockback", 0, 5) : 0, Identifier.parse(fields.text("particle")), color(fields));
            case "drop" -> new Drop(at, ticks, fields.number("ahead", 0, 16), fields.number("reach", 0.5, 32), fields.number("damage", 0, 100),
                    fields.has("knockback") ? fields.number("knockback", 0, 5) : 0, Identifier.parse(fields.text("item")), fields.number("size", 0.1, 16), color(fields));
            case "slam" -> new Slam(at, fields.number("ahead", 0, 16), fields.number("reach", 0.5, 16), color(fields));
            case "motion" -> new Motion(at, ticks, kind(fields), fields.whole("strike", 1, 200));
            case "look" -> new Look(at, ticks, area(fields), Identifier.parse(fields.text("particle")), fields.whole("count", 1, 100),
                    fields.has("height") ? fields.number("height", 0, 5) : 1);
            case "cut" -> new Cut(at, area(fields), fields.has("tilt") ? fields.number("tilt", -90, 90) : 0, color(fields), fields.optionalText("look").orElse(""));
            case "sound" -> new Sound(at, Identifier.parse(fields.text("sound")), fields.number("volume", 0, 4), fields.number("pitch", 0.5, 2));
            default -> throw new IllegalArgumentException(fields.at("type") + " must be dash, leap, strike, wave, drop, slam, motion, look, cut or sound, not " + type);
        };
        fields.end();
        return part;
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

    private static List<SkillMark> marks(Fields fields) {
        List<SkillMark> marks = new ArrayList<>();
        if (fields.has("marks")) {
            for (JsonElement mark : fields.list("marks")) marks.add(SkillMark.parse(Fields.of(mark, fields.at("marks") + "[" + marks.size() + "]")));
        }
        return List.copyOf(marks);
    }

    private static SkillArea area(Fields fields) {
        return new SkillArea(fields.number("reach", 0.1, 32), fields.number("angle", 1, 360));
    }

    /** Reports names the game does not know. */
    default void check(Consumer<String> problem) {
        if (this instanceof Look look && look.options().isEmpty()) problem.accept("shows unknown particle " + look.particle());
        if (this instanceof Wave wave && simple(wave.particle()).isEmpty()) problem.accept("shows unknown particle " + wave.particle());
        if (this instanceof Sound sound && sound.event().isEmpty()) problem.accept("plays unknown sound " + sound.sound());
    }
}
