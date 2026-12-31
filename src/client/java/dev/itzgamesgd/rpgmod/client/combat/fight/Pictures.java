package dev.itzgamesgd.rpgmod.client.combat.fight;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The drawn pictures of strikes (decision 0087), all frames of one side by side in {@code textures/effect/<name>.png}.
 * {@code tools/effects} makes them. Every frame lasts a tick.
 */
final class Pictures {
    /** How a picture stands in the world. */
    private enum Stands {
        /** In the plane a blade goes through, the player where {@code x} and {@code y} are, its top ahead. */
        AHEAD,
        /** The same, but ahead is to its right. */
        ASIDE,
        /** Flat on the screen. */
        SCREEN,
        /** Upright along the way of a dash, one after the other. */
        WAY,
        /** From the player straight ahead, which is to its right, twice and across each other. */
        POINT,
        /** The same from one end of a way to the other, one after the other. */
        BEAM,
        /** On its lower edge, turned to whoever looks ({@link #upright}). */
        UP
    }

    /**
     * @param wide  of one frame, in texels, and {@code high}
     * @param x     where its middle is, and {@code y}: around what the blade turns
     * @param reach how many texels are as far as the blade goes; of what is flat on the screen or stands on the ground, how many make a block
     */
    private record Kind(int frames, int wide, int high, float x, float y, float reach, Stands stands) {
    }

    private static final Map<String, Kind> KINDS = new HashMap<>();

    static {
        KINDS.putAll(Map.of(
            "wide_slash", new Kind(8, 224, 224, 112, 112, 98, Stands.AHEAD),
            "slash", new Kind(6, 192, 192, 93, 96, 96, Stands.ASIDE),
            "ring", new Kind(8, 256, 256, 128, 128, 118, Stands.AHEAD),
            "finisher", new Kind(8, 112, 112, 56, 56, 34, Stands.SCREEN),
            "counter", new Kind(7, 96, 96, 48, 48, 36, Stands.SCREEN),
            "trail", new Kind(8, 128, 64, 0, 64, 48, Stands.WAY)));
        KINDS.putAll(Map.of(
                "thrust", new Kind(6, 176, 56, 0, 28, 176, Stands.POINT),
                "blade", new Kind(3, 144, 72, 72, 5, 72, Stands.AHEAD),
                "burst", new Kind(7, 96, 96, 48, 48, 40, Stands.SCREEN),
                "bolt", new Kind(6, 128, 40, 0, 20, 44, Stands.BEAM),
                "flame", new Kind(8, 36, 52, 18, 52, 52, Stands.UP),
                "pillar", new Kind(10, 64, 168, 32, 168, 168, Stands.UP),
                "shock", new Kind(6, 72, 72, 36, 72, 72, Stands.UP)));
    }
    private static final Map<String, RenderType> TYPES = new HashMap<>();

    private Pictures() {
    }

    /** What it is of, without the rune at its end. */
    private static Optional<Kind> kind(String look) {
        return KINDS.entrySet().stream().filter(kind -> look.equals(kind.getKey()) || look.startsWith(kind.getKey() + "_") && look.indexOf('_', kind.getKey().length() + 1) < 0)
                .map(Map.Entry::getValue).findFirst();
    }

    static boolean has(String look) {
        return kind(look).isPresent();
    }

    /** In ticks. */
    static float life(String look) {
        return kind(look).map(Kind::frames).orElse(0);
    }

    /** It glows, and hides nothing behind it but where it is painted. */
    static RenderType type(String look) {
        return TYPES.computeIfAbsent(look, name -> RenderTypes.eyes(RpgIds.id("textures/effect/" + name + ".png")));
    }

    /**
     * One that burns on and on, or that is one of many. The brush lies where it stands and is turned to whoever looks.
     *
     * @param frame which one, and after the last the first again
     * @param high  in blocks
     */
    static void upright(String look, Brush brush, int frame, float high) {
        Kind kind = kind(look).orElseThrow();
        double left = (double) Math.floorMod(frame, kind.frames) / kind.frames;
        double right = left + 1.0 / kind.frames;
        double half = high * kind.wide / kind.high / 2;
        brush.at(half, high, 0, left, 0).at(-half, high, 0, right, 0).at(-half, 0, 0, right, 1).at(half, 0, 0, left, 1).picture();
    }

    /**
     * @param t    how many ticks it has been there
     * @param size how far the blade goes, or how long the way is, in blocks; of what is flat on the screen, how many times its own size
     * @param side below 0 it goes from the left to the right
     * @param from where in the world a way begins, and {@code yaw} where it goes
     */
    static void draw(String look, Brush brush, float t, double size, float side, Vec3 from, float yaw) {
        Kind kind = kind(look).orElseThrow();
        int frame = (int) t;
        if (frame < 0 || frame >= kind.frames) return;
        double left = (double) frame / kind.frames;
        double right = (double) (frame + 1) / kind.frames;
        double block = size / kind.reach;
        switch (kind.stands) {
            case AHEAD -> {
                // What begins at the picture's left begins there in the world as well, or at the right.
                double way = side < 0 ? 1 : -1;
                double a = way * kind.x * block;
                double b = way * (kind.x - kind.wide) * block;
                double far = kind.y * block;
                double near = (kind.y - kind.high) * block;
                brush.at(a, 0, far, left, 0).at(b, 0, far, right, 0).at(b, 0, near, right, 1).at(a, 0, near, left, 1).picture();
            }
            case ASIDE -> {
                // It begins at the picture's bottom.
                double way = side < 0 ? 1 : -1;
                double begins = way * (kind.high - kind.y) * block;
                double ends = -way * kind.y * block;
                double near = -kind.x * block;
                double far = (kind.wide - kind.x) * block;
                brush.at(ends, 0, near, left, 0).at(ends, 0, far, right, 0).at(begins, 0, far, right, 1).at(begins, 0, near, left, 1).picture();
            }
            case SCREEN -> {
                double half = brush.fits(size * kind.wide / kind.reach / 2);
                brush.at(-half, half, 0, left, 0).at(half, half, 0, right, 0).at(half, -half, 0, right, 1).at(-half, -half, 0, left, 1).picture();
            }
            case POINT -> {
                double high = kind.high / 2.0 * block * 1.2;
                // Where the hand is, or whoever thrusts would look at its rough end.
                double begins = 1.1;
                for (int turn = 0; turn < 2; turn++) {
                    double x = high * Math.cos(Math.PI * (0.15 + 0.5 * turn));
                    double y = high * Math.sin(Math.PI * (0.15 + 0.5 * turn));
                    brush.at(x, y, begins, left, 0).at(x, y, size, right, 0).at(-x, -y, size, right, 1).at(-x, -y, begins, left, 1).picture();
                }
            }
            case BEAM -> {
                double tile = kind.wide / kind.reach;
                double high = kind.high / kind.reach / 2;
                for (double done = 0; done < size; done += tile) {
                    double step = Math.min(size - done, tile);
                    double until = left + step / tile / kind.frames;
                    for (int turn = 0; turn < 2; turn++) {
                        double x = turn == 0 ? high : 0;
                        double y = turn == 0 ? 0 : high;
                        brush.at(x, y, done, left, 0).at(x, y, done + step, until, 0).at(-x, -y, done + step, until, 1).at(-x, -y, done, left, 1).picture();
                    }
                }
            }
            case UP -> throw new IllegalStateException(look + " does not stand by itself");
            case WAY -> {
                // Where in the picture each spot of the world is does not change with where a piece begins, so that the pieces meet.
                double tile = kind.wide / kind.reach;
                double high = kind.high / kind.reach;
                double angle = yaw * Mth.DEG_TO_RAD;
                double start = Mth.positiveModulo(-from.x * Math.sin(angle) + from.z * Math.cos(angle), tile);
                for (double done = 0; done < size - 1.0E-4; ) {
                    double in = (start + done) % tile;
                    double step = Math.min(size - done, tile - in);
                    if (step < 1.0E-4) step = Math.min(size - done, 1.0E-3);
                    double u0 = left + in / tile / kind.frames;
                    double u1 = left + (in + step) / tile / kind.frames;
                    for (double x : new double[] {-0.4, 0.4}) {
                        brush.at(x, high, done, u0, 0).at(x, high, done + step, u1, 0).at(x, 0, done + step, u1, 1).at(x, 0, done, u0, 1).picture();
                    }
                    done += step;
                }
            }
        }
    }
}
