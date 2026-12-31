package dev.itzgamesgd.rpgmod.client.combat.fight;

import dev.itzgamesgd.rpgmod.combat.fight.Effect;
import dev.itzgamesgd.rpgmod.combat.fight.Lasting;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.DoubleFunction;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Air that can be seen (decision 0103): long threads of it that turn around a spot, or go along with somebody. All of them are pieces of the same drawn strip. */
final class Winds {
    static final int VORTEX = 14;
    static final int GALE = 22;
    static final String THREADS = "gust_wind";
    /** So many different threads lie under each other in the picture. */
    private static final int KINDS = 3;
    private static final int PIECES = 26;
    /** Nothing of it goes by right before the eyes: it would be all that is seen. */
    private static final double NEAR = 1.3;
    private static final int LIGHT = 0x5FE0A0;

    private Winds() {
    }

    /**
     * One thread through the air.
     *
     * @param way   where it is, from 0 at its tail to 1 at its head
     * @param wide  half of how high it stands there
     * @param slant how much of that leans away from its middle, which is where the brush lies
     * @param slips how far the air in it has gone on, in lengths of the picture
     * @param clear how well it is seen, from 0 to 1
     */
    private static void thread(Brush brush, int kind, DoubleFunction<Vec3> way, double wide, double slant, double slips, double clear) {
        if (clear <= 0.02) return;
        brush.thins(NEAR);
        double top = (double) Math.floorMod(kind, KINDS) / KINDS;
        double bottom = top + 1.0 / KINDS;
        Vec3 from = way.apply(0);
        for (int i = 0; i < PIECES; i++) {
            double t = (double) i / PIECES;
            double u = (i + 1.0) / PIECES;
            Vec3 to = way.apply(u);
            double left = Mth.positiveModulo(1.6 * t - slips, 1);
            double right = Math.min(1, left + 1.6 / PIECES);
            Vec3 a = up(from, wide * Math.sin(Math.PI * Math.min(1, 0.1 + 0.95 * t)), slant);
            Vec3 b = up(to, wide * Math.sin(Math.PI * Math.min(1, 0.1 + 0.95 * u)), slant);
            double here = clear * ends(t);
            double there = clear * ends(u);
            brush.clear(here).at(from.x - a.x, from.y - a.y, from.z - a.z, left, bottom).at(from.x + a.x, from.y + a.y, from.z + a.z, left, top)
                    .clear(there).at(to.x + b.x, to.y + b.y, to.z + b.z, right, top).at(to.x - b.x, to.y - b.y, to.z - b.z, right, bottom).picture();
            from = to;
        }
    }

    private static Vec3 up(Vec3 at, double wide, double slant) {
        double far = Math.max(1.0E-3, Math.hypot(at.x, at.z));
        return new Vec3(at.x / far * wide * slant, wide * Math.sqrt(1 - slant * slant), at.z / far * wide * slant);
    }

    private static double ends(double t) {
        return Mth.clamp(t * 3.5, 0, 1) * Mth.clamp((1 - t) * 6, 0, 1);
    }

    /** Around an upright middle. */
    private static Vec3 around(double angle, double far, double high) {
        return new Vec3(Math.cos(angle) * far, high, Math.sin(angle) * far);
    }

    // ---- what is over in a moment

    /** Air that is drawn in, lower and faster the nearer it comes. */
    static void vortex(Brush brush, Effect effect, float t) {
        double left = Mth.clamp((VORTEX - t) / 5, 0, 1) * Mth.clamp((t + 1) / 2, 0, 1);
        int many = 9;
        for (int i = 0; i < many; i++) {
            double begins = i * 2.4;
            double late = (i % 3) * 0.09;
            // Its head runs in from the edge, and its tail comes after.
            double head = Mth.clamp(t / 9 + 0.35 - late, 0, 1);
            double tail = Mth.clamp((t - 4) / 9 - late, 0, 1);
            double lift = 0.15 + 0.22 * (i % 4);
            if (head - tail < 0.05) continue;
            thread(brush, i, s -> {
                double in = Mth.lerp(s, tail, head);
                double far = effect.size() * (1 - 0.93 * in);
                return around(begins + 3.6 * Math.pow(in, 1.4) + 0.22 * t, far, lift + 1.1 * in * in);
            }, 0.28, 0.55, 0.12 * t, left);
        }
    }

    /** Air that goes up around somebody. */
    static void gale(Brush brush, Effect effect, float t) {
        int many = 6;
        for (int i = 0; i < many; i++) {
            double begins = i * Mth.TWO_PI / many;
            double late = 1.6 * (i % 3);
            double head = Brush.out((float) ((t - late + 2) / 13));
            double tail = Mth.clamp((t - late - 4) / 14, 0, 1);
            if (head - tail < 0.05) continue;
            thread(brush, i, s -> {
                double up = Mth.lerp(s, tail, head);
                return around(begins + 5.2 * up + 0.25 * t, 0.65 + 0.85 * up, 0.1 + effect.size() * up);
            }, 0.26, 0.2, 0.14 * t, Mth.clamp((GALE - t) / 8, 0, 1));
        }
    }

    /** Air that still turns along the way of a dash. From behind it is seen as rings one in the other. */
    static void wake(Brush brush, Effect effect, float t) {
        double turned = Math.toRadians(effect.yaw());
        double x = -Math.sin(turned);
        double z = Math.cos(turned);
        // Where on its way through the world this piece begins, so that the next one goes on where it ends.
        double done = effect.at().x * x + effect.at().z * z;
        double left = Mth.clamp((Flames.WAKE - t) / 10, 0, 1);
        double far = 0.55 + 0.05 * t;
        brush.thins(NEAR);
        for (int i = 0; i < 3; i++) {
            double begins = i * Mth.TWO_PI / 3;
            for (int k = 0; k < 6; k++) {
                double a = effect.size() * k / 6;
                double b = effect.size() * (k + 1) / 6;
                Vec3 from = beside(x, z, a, begins + 1.5 * (done + a) + 0.3 * t, far);
                Vec3 to = beside(x, z, b, begins + 1.5 * (done + b) + 0.3 * t, far);
                double top = (double) i / KINDS;
                double l = Mth.positiveModulo((done + a) / 3 - 0.06 * t, 1);
                double r = Math.min(1, l + (b - a) / 3);
                double wide = 0.3 * left;
                brush.clear(0.9 * left).at(from.x, from.y - wide, from.z, l, top + 1.0 / KINDS).at(from.x, from.y + wide, from.z, l, top).at(to.x, to.y + wide, to.z, r, top).at(to.x, to.y - wide, to.z, r, top + 1.0 / KINDS).picture();
            }
        }
    }

    private static Vec3 beside(double x, double z, double ahead, double angle, double far) {
        double side = Math.cos(angle) * far;
        return new Vec3(x * ahead + z * side, 0.95 + Math.sin(angle) * far, z * ahead - x * side);
    }

    // ---- what goes along with somebody

    /** A whirlwind around everyone who runs in one. */
    static void draw(LevelRenderContext context, ClientLevel level, Vec3 camera, float now) {
        Map<Entity, Bodies.On> all = Bodies.with(level, Lasting.GALE);
        if (all.isEmpty()) return;
        float part = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        List<Map.Entry<Entity, Bodies.On>> winds = List.copyOf(all.entrySet());
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), FightEffects.LIGHT, (pose, buffer) -> winds.forEach(one -> specks(new Brush(pose, buffer, one.getKey().getPosition(part).subtract(camera)), one.getValue(), now)));
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), Pictures.type(THREADS), (pose, buffer) -> winds.forEach(one ->
                whirlwind(new Brush(pose, buffer, one.getKey().getPosition(part).subtract(camera)), one.getValue(), now, Bodies.own(one.getKey()))));
    }

    private static double seen(Bodies.On on, float now) {
        return Mth.clamp((now - on.since()) / 6, 0, 1) * Mth.clamp((on.until() - now) / 8, 0, 1);
    }

    private static void whirlwind(Brush brush, Bodies.On on, float now, boolean own) {
        double seen = seen(on, now);
        int many = 15;
        for (int i = 0; i < many; i++) {
            int which = i;
            double high = (double) i / (many - 1);
            // Narrow below and wide above, as such winds are. Whoever is in it has to see ahead: nothing thick goes by before their eyes.
            boolean before = own && high > 0.3 && high < 0.85;
            double far = on.much() * (0.42 + 0.58 * high) * (0.88 + 0.16 * (i % 3));
            double turns = now * (0.34 - 0.12 * high) + i * 2.4;
            double long_ = 2.1 + 0.7 * (i % 2);
            thread(brush, i, s -> around(turns + long_ * s, far * (1 + 0.05 * Math.sin(3 * s + which)), 0.12 + 2.9 * high + 0.18 * Math.sin(now * 0.12 + which + 2 * s)),
                    before ? 0.14 : 0.32, 0.35, now * 0.05, seen * (before ? 0.5 : 0.9));
        }
        // Dust over the ground at its edge.
        for (int i = 0; i < 6; i++) {
            double turns = now * 0.3 + i * Mth.TWO_PI / 6;
            thread(brush, i, s -> around(turns + 1.3 * s, on.much() * (0.96 + 0.06 * s), 0.1), 0.3, 0.92, now * 0.05, 0.8 * seen);
        }
    }

    /** What is carried around in it. */
    private static void specks(Brush brush, Bodies.On on, float now) {
        double seen = seen(on, now);
        Random random = new Random(7);
        for (int i = 0; i < 34; i++) {
            double high = random.nextDouble();
            double far = on.much() * (0.4 + 0.6 * high) * (0.75 + 0.35 * random.nextDouble());
            double angle = now * (0.36 - 0.12 * high) + random.nextDouble() * Mth.TWO_PI;
            double up = Mth.positiveModulo(high * 3 + now * 0.03, 3);
            Vec3 a = around(angle, far, up);
            Vec3 b = around(angle - 0.13, far, up);
            double wide = 0.011;
            brush.to(a.x, a.y - wide, a.z, seen).to(a.x, a.y + wide, a.z, seen).to(b.x, b.y + wide * 0.3, b.z, 0).to(b.x, b.y - wide * 0.3, b.z, 0).fill(LIGHT);
        }
    }
}
