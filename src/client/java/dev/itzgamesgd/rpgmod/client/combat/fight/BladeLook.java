package dev.itzgamesgd.rpgmod.client.combat.fight;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.Locale;
import java.util.Random;
import java.util.stream.Stream;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * How each rune lives on its blade ({@link LivingBlade}). Nothing here is remembered: a flame is one of many that come and go,
 * and the time says how far each of them has come.
 */
enum BladeLook {
    /**
     * The whole blade burns. Sheets of fire stand on both its edges and on its faces, and before and behind it are single fires, so
     * that it is all in flames from every side. They rise as fire does, however the blade is held.
     */
    FIRE {
        private static final int GLOW = 0xFF6A20;
        private static final int FRAMES = 16;
        /** A sheet is this many times as long as it is high. */
        private static final float LONG = 128F / 56;
        /** Of a single fire: how many different ones the picture holds, and how wide each is for its height. */
        private static final int KINDS = Pictures.FLAMES;
        private static final float WIDE = 44F / 56;

        @Override
        void draw(BladeBrush brush, LivingBlade.Blade blade, int strength, LivingBlade.Seen seen, float now, Submit submit) {
            float high = 6.4F + 1.1F * strength;
            float flicker = 0.86F + 0.09F * Mth.sin(now * 0.7F) + 0.05F * Mth.sin(now * 1.9F + 1);
            if (!seen.window()) submit.as(FightEffects.LIGHT, (pose, buffer) -> {
                glow(brush.on(pose, buffer), blade, GLOW, 5, (0.16F + 0.07F * strength) * flicker);
                glow(brush, blade, GLOW, 2, (0.2F + 0.1F * strength) * flicker);
            });
            int fires = seen.window() ? 6 : 7 + 2 * strength;
            submit.as(picture("flame_fire"), (pose, buffer) -> fires(brush.on(pose, buffer), blade, fires, high, now, -1, 0.9F));
            submit.as(picture("blaze_fire"), (pose, buffer) -> {
                brush.on(pose, buffer);
                sheet(brush, blade, 0, -1, high, now, 5, 0.9F);
                sheet(brush, blade, 1, 0, high, now, 0, 1);
                sheet(brush, blade, -1, 0, high * 0.95F, now, 9, 1);
                sheet(brush, blade, 0, 1, high * 0.8F, now, 13, 0.85F);
            });
            submit.as(picture("flame_fire"), (pose, buffer) -> fires(brush.on(pose, buffer), blade, fires + 3, high * 0.62F, now, 1, 0.85F));
            submit.as(picture("plain"), (pose, buffer) -> {
                brush.on(pose, buffer);
                Vector3f up = brush.up();
                for (int i = 0; i < 6 + 5 * strength; i++) {
                    One one = new One(100 + i, now, 18, 12);
                    float y = Mth.lerp(one.next(), blade.low(), blade.ends());
                    float swing = 6 * one.next();
                    Vector3f at = new Vector3f((one.next() * 2 - 1) * blade.half(y), y, (one.next() - 0.5F) * blade.deep()).add(new Vector3f(up).mul(1 + 15 * one.age))
                            .add(1.3F * Mth.sin(6 * one.age + swing), 0.8F * one.age, 0.9F * Mth.cos(5 * one.age + swing));
                    brush.sprite(at, 0.17F * (1.2F - 0.9F * one.age), one.age * 9, 0, 1, 1, one.age < 0.35F ? 0xFFE08A : one.age < 0.7F ? 0xFFA62D : 0xD4480F);
                }
            });
        }

        /**
         * One sheet of fire all along the blade.
         *
         * @param side  on which edge it stands: -1 or 1, or 0 for the middle
         * @param face  before which face: -1 or 1, or 0 for between them
         * @param later how many moments it is ahead of the others, so that no two are alike
         */
        private void sheet(BladeBrush brush, LivingBlade.Blade blade, int side, int face, float high, float now, int later, float clear) {
            Vector3f way = brush.up().add(0.34F * side, 0, 0.2F * face).normalize();
            float frame = Math.floorMod((int) (now * 0.95F) + later, FRAMES);
            float tile = high * LONG;
            float in = tile * (later * 0.37F % 1);
            for (float y = blade.low() - 0.5F; y < blade.ends() - 0.05F; ) {
                // Never over the seam of the picture, for there the next moment begins.
                float step = Math.min(Math.min(tile - in, 2.6F), blade.ends() - y);
                if (step < 0.01F) {
                    in = 0;
                    continue;
                }
                float next = y + step;
                float ends = Mth.clamp((blade.ends() - next) / 5 + 0.15F, 0, 1);
                float left = (frame + in / tile) / FRAMES;
                float right = (frame + (in + step) / tile) / FRAMES;
                Vector3f a = stands(blade, y, side, face);
                Vector3f b = stands(blade, next, side, face);
                brush.quad(a, left, 1, b, right, 1, new Vector3f(way).mul(high * grows(blade, next, now, later)).add(b), right, 0, new Vector3f(way).mul(high * grows(blade, y, now, later)).add(a), left, 0, 0xFFFFFF, clear * ends, clear * ends);
                y = next;
                in += step;
            }
        }

        private Vector3f stands(LivingBlade.Blade blade, float y, int side, int face) {
            // Its foot is a little below the edge, where the metal hides it.
            return new Vector3f(side * blade.half(y) * 0.8F, y, face * blade.deep() * 1.05F);
        }

        /** Lower at the guard, and nowhere the same for long. */
        private float grows(LivingBlade.Blade blade, float y, float now, int later) {
            float far = (y - blade.low()) / (blade.ends() - blade.low());
            return (0.5F + 0.5F * Math.min(1, far * 3.5F)) * (0.92F + 0.16F * Mth.sin(now * 0.31F + y * 0.55F + later) + 0.08F * Mth.sin(now * 0.83F - y * 0.9F));
        }

        /** Single fires along the blade that are turned to the eye. {@code before} is 1 for those before it and -1 for those behind. */
        private void fires(BladeBrush brush, LivingBlade.Blade blade, int many, float high, float now, int before, float clear) {
            Vector3f up = brush.up();
            for (int i = 0; i < many; i++) {
                float y = Mth.lerp((i + (before > 0 ? 0.75F : 0.45F)) / many, blade.low(), blade.ends());
                // One on this edge, the next on that, and the third in the middle.
                Vector3f at = new Vector3f((i % 3 - 1) * 0.62F * blade.half(y), y, 0);
                at.add(brush.towards(at).mul(before * (blade.deep() + 0.6F))).sub(new Vector3f(up).mul(0.2F * high));
                float size = high * (0.85F + 0.3F * (i * 0.618F % 1)) * grows(blade, y, now, 3 * i);
                int moment = Math.floorMod((int) (now * 0.95F) + 5 * i + (before > 0 ? 7 : 0), FRAMES);
                float left = (i % KINDS * FRAMES + moment) / (float) (KINDS * FRAMES);
                brush.picture(at, new Vector3f(up).add((i % 2 - 0.5F) * 0.25F, 0, 0).mul(size), size * WIDE / 2, left, left + 1F / (KINDS * FRAMES), clear);
            }
        }
    },
    /** Small bolts that break out of the metal, leap a short way along it and are gone, now here and now there. */
    LIGHTNING {
        private static final int GLOW = 0xFFD42E;
        private static final int RIM = 0xFFC800;
        private static final int HEART = 0xFFFBD2;
        private static final int FLASHES = 5;
        private static final int CORNERS = 6;

        @Override
        void draw(BladeBrush brush, LivingBlade.Blade blade, int strength, LivingBlade.Seen seen, float now, Submit submit) {
            int many = 2 + 3 * strength;
            float gap = 13 - 2 * strength;
            if (!seen.window()) submit.as(FightEffects.LIGHT, (pose, buffer) -> {
                brush.on(pose, buffer);
                // The whole blade flashes up a little with every bolt.
                float flash = 0;
                for (int i = 0; i < many; i++) flash = Math.max(flash, 1 - since(i, now, gap) / 3);
                glow(brush, blade, GLOW, 2, (strength > 2 ? 0.34F : 0.1F) + 0.16F * Math.max(0, flash));
            });
            submit.as(picture("plain"), (pose, buffer) -> {
                brush.on(pose, buffer);
                for (int i = 0; i < many; i++) {
                    float since = since(i, now, gap);
                    if (since < 3.4F) bolt(brush, blade, new One(i, now, gap, 5), i, (int) since, strength);
                }
            });
            submit.as(picture("pop_lightning"), (pose, buffer) -> {
                brush.on(pose, buffer);
                for (int i = 0; i < many; i++) {
                    int frame = (int) since(i, now, gap);
                    if (frame >= FLASHES) continue;
                    One one = new One(i, now, gap, 5);
                    float size = 1.5F + 0.9F * new Random(one.seed).nextFloat() + 0.25F * strength;
                    brush.sprite(begins(blade, one, i), size, one.seed % 7, (float) frame / FLASHES, (frame + 1F) / FLASHES, 1);
                }
            });
        }

        private static float since(int which, float now, float gap) {
            One one = new One(which, now, gap, 5);
            return one.age * one.life;
        }

        /** At one of the edges, or on a face. */
        private static Vector3f begins(LivingBlade.Blade blade, One one, int which) {
            float y = Mth.lerp(one.next(), blade.low() + 1, blade.ends() - 1);
            return which % 3 == 0 ? new Vector3f((one.next() - 0.5F) * blade.half(y), y, (which % 2 == 0 ? 1 : -1) * (blade.deep() + 0.35F)) : new Vector3f((which % 3 == 1 ? 1 : -1) * (blade.half(y) + 0.1F), y, 0);
        }

        /** Every tick it takes another way from where it has begun to where it goes. */
        private static void bolt(BladeBrush brush, LivingBlade.Blade blade, One one, int which, int tick, int strength) {
            Vector3f from = begins(blade, one, which);
            float long_ = (one.next() < 0.5F ? -1 : 1) * (4 + 4 * one.next() + strength);
            float y = Mth.clamp(from.y + long_, blade.low(), blade.ends());
            boolean face = which % 3 == 0;
            float side = Math.signum(from.x);
            Vector3f to = new Vector3f(face ? -from.x : side * (blade.half(y) + 0.2F), y, from.z);
            float out = face ? 0 : 1.4F + 1.8F * one.next();
            Random jags = new Random(one.seed * 31L + tick);
            Vector3f[] corners = new Vector3f[CORNERS];
            for (int i = 0; i < CORNERS; i++) {
                float t = (float) i / (CORNERS - 1);
                float bend = Mth.sin(t * Mth.PI);
                corners[i] = new Vector3f(from).lerp(to, t).add(side * out * bend, 0, 0);
                if (i > 0 && i < CORNERS - 1) corners[i].add((jags.nextFloat() - 0.5F) * 1.9F, (jags.nextFloat() - 0.5F) * 1.2F, face ? 0 : (jags.nextFloat() - 0.5F) * 1.6F);
            }
            float wide = tick < 2 ? 1 : 0.65F;
            for (int i = 1; i < CORNERS; i++) brush.line(corners[i - 1], corners[i], 0.62F * wide, RIM, 1);
            for (int i = 1; i < CORNERS; i++) brush.line(corners[i - 1], corners[i], 0.26F * wide, HEART, 1);
            // One splinter that leads away from the metal.
            Vector3f end = new Vector3f(corners[2]).add(face ? jags.nextFloat() - 0.5F : side * (1 + 1.6F * jags.nextFloat()), 1.6F * (jags.nextFloat() - 0.3F), 0);
            brush.line(corners[2], end, 0.42F * wide, RIM, 1);
            brush.line(corners[2], end, 0.18F * wide, HEART, 1);
        }
    },
    /** Threads of wind that run around the blade from the guard to beyond its point. */
    WIND {
        private static final int GLOW = 0x5FE0A0;
        private static final int BRIGHT = 0xE6FFF0;
        private static final int KINDS = 3;
        private static final int PIECES = 22;
        /** How much of the way one thread covers. */
        private static final float LONG = 0.62F;

        @Override
        void draw(BladeBrush brush, LivingBlade.Blade blade, int strength, LivingBlade.Seen seen, float now, Submit submit) {
            if (!seen.window()) submit.as(FightEffects.LIGHT, (pose, buffer) -> glow(brush.on(pose, buffer), blade, GLOW, 2.2F, 0.08F + 0.05F * strength));
            int many = 2 + 2 * strength;
            submit.as(picture("gust_wind"), (pose, buffer) -> {
                brush.on(pose, buffer);
                for (int i = 0; i < many; i++) thread(brush, blade, i, many, now, (float) (i % KINDS) / KINDS, 1.7F + 0.6F * (i % 2) + 0.2F * strength);
            });
            submit.as(picture("plain"), (pose, buffer) -> {
                brush.on(pose, buffer);
                for (int i = 0; i < many; i++) edge(brush, blade, i, many, now);
                // Specks that are carried along, and are seen where the wind itself is not.
                for (int i = 0; i < 3 * strength; i++) {
                    One one = new One(200 + i, now, 15, 8);
                    float far = 0.9F + 0.8F * one.next();
                    Vector3f at = around(blade, one.age * 1.12F, one.next() * Mth.TWO_PI, far);
                    brush.line(at, around(blade, one.age * 1.12F + 0.035F, one.seed % 7, far).lerp(at, 0.55F), 0.24F, i % 3 == 0 ? BRIGHT : 0x9CF0C4, 1 - one.age * 0.6F);
                }
            });
        }

        /** Somewhere along the way around the blade, which goes from 0 at the guard to 1 at the point and on. */
        private static Vector3f around(LivingBlade.Blade blade, float way, float begins, float off) {
            float y = Mth.lerp(way, blade.low() + 0.5F, blade.ends() + 1);
            float angle = begins + way * Mth.TWO_PI * 1.7F;
            return new Vector3f(Mth.cos(angle) * (Math.max(0.6F, blade.half(y)) + off), y, Mth.sin(angle) * (blade.deep() + off * 1.35F));
        }

        /** Where a thread's end is: it begins behind the guard and is gone when all of it has left the point. */
        private static One flows(int which, int many, float now) {
            return new One(which, now + which * 24F / many, 24, 0);
        }

        private static float fades(float t, float way) {
            return Math.min(1, t * 3) * Math.min(1, (1 - t) * 6) * Mth.clamp((1.08F - way) * 6, 0, 1);
        }

        private static void thread(BladeBrush brush, LivingBlade.Blade blade, int which, int many, float now, float top, float wide) {
            One one = flows(which, many, now);
            float begins = which * 2.4F + one.cycle * 1.3F;
            float tail = one.age * (1.05F + LONG) - LONG;
            for (int i = 0; i < PIECES; i++) {
                float t = (float) i / PIECES;
                float u = t + 1F / PIECES;
                float from = tail + LONG * t;
                float to = tail + LONG * u;
                if (from < 0 || from > 1.08F) continue;
                Vector3f a = around(blade, from, begins, 0.9F);
                Vector3f b = around(blade, to, begins, 0.9F);
                float w = wide * Mth.sin(Mth.PI * Math.min(1, 0.12F + t * 0.95F));
                float v = wide * Mth.sin(Mth.PI * Math.min(1, 0.12F + u * 0.95F));
                // The picture slides back along it, so the air is faster than the thread.
                float left = 1.4F * t - now * 0.05F;
                float shift = Mth.floor(left);
                float x = left - shift;
                float next = Math.min(1, x + 1.4F / PIECES);
                brush.quad(new Vector3f(a).add(0, -w, 0), x, top + 1F / KINDS, new Vector3f(a).add(0, w, 0), x, top, new Vector3f(b).add(0, v, 0), next, top, new Vector3f(b).add(0, -v, 0), next, top + 1F / KINDS, 0xFFFFFF, fades(t, from), fades(u, to));
            }
        }

        /** The bright line in each thread. */
        private static void edge(BladeBrush brush, LivingBlade.Blade blade, int which, int many, float now) {
            One one = flows(which, many, now);
            float begins = which * 2.4F + one.cycle * 1.3F;
            float tail = one.age * (1.05F + LONG) - LONG;
            for (int i = PIECES / 3; i < PIECES - 1; i++) {
                float t = (float) i / PIECES;
                float from = tail + LONG * t;
                if (from < 0 || from > 1.05F) continue;
                brush.line(around(blade, from, begins, 1), around(blade, from + LONG / PIECES, begins, 1), 0.34F * Math.min(1, (1 - t) * 3), BRIGHT, fades(t, from));
            }
        }
    },
    /** Cold air that sinks off the blade, light that flashes up on it, and snow. */
    ICE {
        private static final int GLOW = 0x5FB4FF;

        @Override
        void draw(BladeBrush brush, LivingBlade.Blade blade, int strength, LivingBlade.Seen seen, float now, Submit submit) {
            if (!seen.window()) submit.as(FightEffects.LIGHT, (pose, buffer) -> glow(brush.on(pose, buffer), blade, GLOW, 2.2F, 0.14F + 0.07F * strength));
            submit.as(picture("mist_ice"), (pose, buffer) -> {
                brush.on(pose, buffer);
                Vector3f down = brush.up().negate();
                for (int i = 0; i < 5 + 4 * strength; i++) {
                    One one = new One(i, now, 26, 10);
                    float y = Mth.lerp((i + one.next()) / (5 + 4 * strength), blade.low(), blade.ends() - 1);
                    Vector3f at = new Vector3f((one.next() * 2 - 1) * blade.half(y), y, (one.next() * 2 - 1) * blade.deep()).add(new Vector3f(down).mul(0.5F + 5 * one.age * one.age + 1.5F * one.age))
                            .add((one.next() - 0.5F) * 3 * one.age, 0, (one.next() - 0.5F) * 3 * one.age);
                    float left = i % 4 / 4F;
                    brush.sprite(at, 1.3F + 1.5F * one.age, 0, left, left + 0.25F, 0.85F * Mth.sin(Mth.PI * Math.min(1, one.age * 1.05F)));
                }
            });
            submit.as(picture("glint_ice"), (pose, buffer) -> {
                brush.on(pose, buffer);
                for (int i = 0; i < 2 + 2 * strength; i++) {
                    One one = new One(300 + i, now, 14, 8);
                    int frame = (int) (one.age * one.life / 1.4F);
                    if (frame >= 5) continue;
                    float y = Mth.lerp(one.next(), blade.low() + 1, blade.ends());
                    brush.sprite(new Vector3f((one.next() * 2 - 1) * blade.half(y), y, (i % 2 == 0 ? 1 : -1) * (blade.deep() + 0.4F)), 1.1F + 0.9F * one.next(), 0, frame / 5F, (frame + 1) / 5F, 1);
                }
            });
            submit.as(picture("flake_ice"), (pose, buffer) -> {
                brush.on(pose, buffer);
                Vector3f down = brush.up().negate();
                for (int i = 0; i < 3 * strength; i++) {
                    One one = new One(400 + i, now, 30, 12);
                    float y = Mth.lerp(one.next(), blade.low(), blade.ends());
                    Vector3f at = new Vector3f((one.next() * 2 - 1) * (blade.half(y) + 1.5F), y, (one.next() * 2 - 1) * (blade.deep() + 1.5F)).add(new Vector3f(down).mul(7 * one.age - 1))
                            .add(Mth.sin(6 * one.age + i) * 0.8F, 0, Mth.cos(6 * one.age + i) * 0.8F);
                    float left = i % 3 / 3F;
                    brush.sprite(at, 0.62F, one.age * 4 + i, left, left + 1F / 3, Math.min(1, 5 * (1 - one.age)));
                }
            });
        }
    };

    static final Codec<BladeLook> CODEC = Codec.STRING.comapFlatMap(name -> Stream.of(values()).filter(look -> look.name().toLowerCase(Locale.ROOT).equals(name)).findFirst()
            .map(DataResult::success).orElseGet(() -> DataResult.error(() -> "nothing lives on a blade like " + name)), look -> look.name().toLowerCase(Locale.ROOT));

    /** Hands on what is to be drawn, once for every kind of ink. */
    interface Submit {
        void as(RenderType type, Drawn drawn);
    }

    interface Drawn {
        void to(PoseStack.Pose pose, VertexConsumer buffer);
    }

    /**
     * One of many that come and go in turn: another place and size every time, but the same as long as it is there.
     */
    private static final class One {
        final int cycle;
        final int seed;
        /** How long it is there, in ticks, and how much of that is over, from 0 to 1. */
        final float life;
        final float age;
        private final Random random;

        /** @param life how long at least, and {@code more} how much longer at most */
        One(int which, float now, float life, float more) {
            Random own = new Random(which * 7919L + 17);
            this.life = life + more * own.nextFloat();
            float turns = more == 0 ? now / this.life : now / this.life + own.nextFloat();
            cycle = Mth.floor(turns);
            age = turns - cycle;
            seed = Math.abs(which * 7919 + cycle * 104729);
            random = new Random(seed);
            // The first numbers of seeds that follow each other are much alike.
            random.nextInt();
        }

        float next() {
            return random.nextFloat();
        }
    }

    private static RenderType picture(String name) {
        return RenderTypes.eyes(RpgIds.id("textures/effect/" + name + ".png"));
    }

    /** Light all along the blade. */
    private static void glow(BladeBrush brush, LivingBlade.Blade blade, int color, float over, float strength) {
        Vector3f from = new Vector3f(0, blade.low(), 0);
        Vector3f point = new Vector3f(0, blade.point(), 0);
        brush.shine(from, point, blade.wide() + over, color, strength * 0.8F, strength);
        brush.shine(point, new Vector3f(0, blade.ends() + over, 0), blade.wide() * 0.6F + over, color, strength, 0);
    }

    /** @param strength 1 or 2 with the grade of the rune, and 1 more while a skill waits in the sword */
    abstract void draw(BladeBrush brush, LivingBlade.Blade blade, int strength, LivingBlade.Seen seen, float now, Submit submit);
}
