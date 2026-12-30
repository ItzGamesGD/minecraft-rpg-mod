package dev.itzgamesgd.rpgmod.combat.fight;

import dev.itzgamesgd.rpgmod.core.data.Fields;
import java.util.Optional;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * One blow of an {@link Attack}.
 *
 * @param at        the tick at which it falls
 * @param until     the last tick at which it meets anyone: the same, but for a body that runs into people
 * @param aims      how many ticks before it falls it no longer follows whom it is for: where its circle lies and which
 *                  way its line runs. Empty for as early as it can
 * @param reach     of the arc from the fighter's middle, the circle's radius, or how long the line is
 * @param degrees   arc only
 * @param width     how wide a line is, or what flies or runs along it
 * @param damage    a boss's as it is; of others, times their own
 * @param parryable false: only a dodge or leaving helps
 * @param stone     whether violet stone shoots out of the ground where it falls
 * @param more      how many others fall together with it: of a circle around it, of a line to both sides of it (decision 0094)
 * @param apart     how far those are from it and from each other: of a circle in blocks, of a line in degrees
 */
public record Blow(int at, int until, Optional<Integer> aims, Shape shape, double reach, double degrees, double width, double damage, boolean parryable, boolean stone,
                   int more, double apart) {
    public enum Shape {
        /** In front. */
        ARC,
        /** On the ground, where the target stood. */
        CIRCLE,
        /** On the ground all around the fighter. */
        AROUND,
        /** Straight on, through the target. */
        LINE,
        /** The fighter itself, on its way. */
        BODY,
        /** What it throws, straight on. */
        THROWN,
        /** The same, which then comes back to its hand. */
        RETURNS;

        static Shape parse(Fields fields) {
            String name = fields.text("shape");
            for (Shape shape : values()) if (shape.name().toLowerCase(java.util.Locale.ROOT).equals(name)) return shape;
            throw new IllegalArgumentException(fields.at("shape") + " cannot be " + name);
        }

        /** Whether it runs along a line that is fixed before it falls. */
        boolean straight() {
            return this == LINE || this == BODY || this == THROWN || this == RETURNS;
        }

        boolean flies() {
            return this == THROWN || this == RETURNS;
        }
    }

    /** Ticks from which one can read a blow. */
    static final int LEAST = 6;

    /** @param usual what the attack says about all of its blows, for what this one does not say itself */
    static Blow parse(Fields fields, Fields usual) {
        int at = fields.whole("at", LEAST, Attack.LONGEST);
        Shape shape = Shape.parse(either(fields, usual, "shape"));
        boolean parryable = either(fields, usual, "parryable").truth("parryable");
        if (shape == Shape.ARC && !parryable) throw new IllegalArgumentException(fields.at("parryable") + " must be true for an arc: only circles and lines show on the ground");
        int more = has(fields, usual, "more") ? either(fields, usual, "more").whole("more", 1, 12) : 0;
        if (more > 0 && (shape == Shape.ARC || shape == Shape.AROUND || shape == Shape.BODY || shape == Shape.RETURNS)) throw new IllegalArgumentException(fields.at("more") + " is only for circles, lines and what is thrown");
        if (more % 2 != 0 && shape != Shape.CIRCLE) throw new IllegalArgumentException(fields.at("more") + " must be even: as many to one side as to the other");
        return new Blow(at, shape == Shape.BODY ? either(fields, usual, "until").whole("until", at, Attack.LONGEST) : at,
                has(fields, usual, "aims") ? Optional.of(either(fields, usual, "aims").whole("aims", 0, Attack.LONGEST)) : Optional.empty(), shape,
                shape == Shape.BODY ? 1 : either(fields, usual, "reach").number("reach", 0.5, 20),
                shape == Shape.ARC ? either(fields, usual, "degrees").number("degrees", 10, 360) : 360,
                shape.straight() ? either(fields, usual, "width").number("width", 0.5, 8) : 0,
                either(fields, usual, "damage").number("damage", 0, 1000), parryable,
                has(fields, usual, "stone") && either(fields, usual, "stone").truth("stone"),
                more, more > 0 ? either(fields, usual, "apart").number("apart", 1, 60) : 0);
    }

    private static boolean has(Fields fields, Fields usual, String field) {
        boolean own = fields.has(field);
        // Asked even so: a field that every blow says itself is not an unknown one.
        return usual.has(field) || own;
    }

    private static Fields either(Fields fields, Fields usual, String field) {
        has(fields, usual, field);
        return fields.has(field) || !usual.has(field) ? fields : usual;
    }

    /** From when on it is fixed where it falls, if the one before it fell then. */
    int fixed(int before) {
        return aims.map(ticks -> Math.max(before, at - ticks)).orElse(shape == Shape.ARC ? before + (at - before) / 2 : before);
    }

    /**
     * Whether it meets somebody who stands there, from the fighter's own spot.
     *
     * @param dx    from the fighter, or for a circle from its middle, to them
     * @param yaw   which way the fighter faces
     * @param along which way the line runs, of length 1
     */
    boolean meets(double dx, double dy, double dz, float yaw, Vec3 along) {
        double far = Math.hypot(dx, dz);
        return switch (shape) {
            case CIRCLE, AROUND -> far <= reach && Math.abs(dy) < 2;
            case LINE -> {
                double on = dx * along.x + dz * along.z;
                yield on >= -0.5 && on <= reach && Math.abs(dx * along.z - dz * along.x) <= width / 2 && Math.abs(dy) < 2;
            }
            case ARC -> far <= reach && Math.abs(dy) <= 2.5
                    // Whoever stands inside of it is hit from any side.
                    && (far < 0.6 || Math.abs(Mth.wrapDegrees(Math.toDegrees(Math.atan2(-dx, dz)) - yaw)) <= degrees / 2);
            case BODY -> far <= width / 2 + 0.3 && Math.abs(dy) < 2;
            case THROWN, RETURNS -> false;
        };
    }
}
