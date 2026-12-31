package dev.itzgamesgd.rpgmod.client.combat.fight;

import dev.itzgamesgd.rpgmod.combat.fight.Effect;
import dev.itzgamesgd.rpgmod.combat.fight.Lasting;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Ice that stands in the world (decision 0103): spikes out of the ground, crystals on enemies, and the block around whoever is frozen. {@link Colds} has the cold on the ground. */
final class Ices {
    static final int SPIKES = 34;
    static final int BREATH = 16;
    static final String MIST = "mist_ice";
    static final String FLAKES = "flake_ice";
    static final int PUFFS = 4;
    /** How much of what is behind it a block of ice hides. */
    private static final double BLOCK = 0.62;
    private static final int BREAKS = 16;

    /** Somebody's ice that has just broken: how wide and high it was. */
    private record Broken(Vec3 at, float since, double wide, double high) {
    }

    /** One spike of ice, from its foot along that way. {@code half} is how thick it is, and {@code kind} which one, as any number. */
    record Spike(Vec3 foot, Vec3 way, double half, int kind) {
        void draw(Brush brush) {
            brush.copy().move(foot.x, foot.y, foot.z).spike(way, half, kind);
        }
    }

    private static final List<Broken> BROKEN = new ArrayList<>();

    private Ices() {
    }

    static void clear() {
        BROKEN.clear();
    }

    static void tick() {
        BROKEN.removeIf(one -> FightEffects.now() - one.since > BREAKS);
    }

    static void breaks(Entity who) {
        BROKEN.add(new Broken(who.position(), FightEffects.now(), who.getBbWidth(), who.getBbHeight()));
    }

    // ---- out of the ground

    /** All spikes of one effect, as high as they are now. */
    static List<Spike> spikes(ClientLevel level, Effect effect, float t) {
        Random random = new Random(Double.hashCode(effect.at().x + 3 * effect.at().z));
        List<Spike> all = new ArrayList<>();
        int many = Math.round(effect.spread());
        boolean clump = effect.tilt() == 0;
        for (int i = 0; i < many; i++) {
            double far = clump ? (i == 0 ? 0 : effect.size() * (0.45 + 0.5 * random.nextDouble())) : effect.size() * (0.32 + 0.68 * Math.sqrt((i + random.nextDouble()) / many));
            double angle = clump ? i * 2.4 + random.nextDouble() * 0.6 : Math.toRadians(effect.yaw() + (2 * random.nextDouble() - 1) * effect.tilt() / 2);
            double x = clump ? Math.cos(angle) : -Math.sin(angle);
            double z = clump ? Math.sin(angle) : Math.cos(angle);
            double high = clump ? (i == 0 ? 1.9 : 0.8 + 0.6 * random.nextDouble()) * (0.7 + 0.45 * effect.size()) : 0.7 + 0.9 * random.nextDouble();
            double leans = clump ? (i == 0 ? 0.06 : 0.35 + 0.25 * random.nextDouble()) : 0.15 + 0.3 * random.nextDouble();
            // Those farther away come later.
            double grown = grown(t - (clump ? 0.8 * random.nextDouble() : 1 + 5 * far / effect.size()), SPIKES - 8 + 3 * random.nextDouble() - (clump ? 0 : 6 * far / effect.size()));
            double y = GroundMarks.ground(level, effect.at().x + x * far, effect.at().y, effect.at().z + z * far);
            if (grown <= 0.03 || Double.isNaN(y)) continue;
            add(all, new Vec3(x * far, y - effect.at().y - 0.1, z * far), new Vec3(x * leans, 1, z * leans).normalize().scale(high * grown), high * (0.13 + 0.04 * random.nextDouble()), i, clump ? 0 : 2, random);
        }
        return all;
    }

    /** It shoots up a little too high, stands, and sinks back. */
    private static double grown(double t, double until) {
        if (t <= 0) return 0;
        double up = t < 2 ? 1.12 * t / 2 : 1 + 0.12 * Math.max(0, 1 - (t - 2) / 2);
        return up * Mth.clamp((until + 6 - t) / 6, 0, 1);
    }

    /** A spike with smaller ones at its foot. */
    private static void add(List<Spike> all, Vec3 foot, Vec3 way, double half, int kind, int small, Random random) {
        all.add(new Spike(foot, way, half, kind));
        for (int i = 0; i < small; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            double high = way.length() * (0.35 + 0.25 * random.nextDouble());
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            all.add(new Spike(foot.add(out.scale(half * 1.5)), out.scale(0.55).add(0, 1, 0).normalize().scale(high), half * 0.55, kind + i + 1));
        }
    }

    /** What has shot up beside the way of a dash. */
    static List<Spike> beside(ClientLevel level, Effect effect, float t) {
        double turned = Math.toRadians(effect.yaw());
        Random random = new Random(Double.hashCode(effect.at().x + 5 * effect.at().z));
        List<Spike> all = new ArrayList<>();
        for (double far = 0.2; far < effect.size(); far += 0.42) {
            int side = random.nextBoolean() ? 1 : -1;
            double off = side * (0.25 + 0.4 * random.nextDouble());
            double x = -Math.sin(turned) * far + Math.cos(turned) * off;
            double z = Math.cos(turned) * far + Math.sin(turned) * off;
            double high = 0.4 + 0.6 * random.nextDouble();
            double grown = grown(t + 1, Flames.WAKE - 8 + 4 * random.nextDouble());
            double y = GroundMarks.ground(level, effect.at().x + x, effect.at().y, effect.at().z + z);
            if (grown <= 0.03 || Double.isNaN(y)) continue;
            // They lean out, and the way it went.
            Vec3 way = new Vec3(Math.cos(turned) * side * 0.5 - Math.sin(turned) * 0.35, 1, Math.sin(turned) * side * 0.5 + Math.cos(turned) * 0.35).normalize().scale(high * grown);
            add(all, new Vec3(x, y - effect.at().y - 0.06, z), way, 0.11 * (0.6 + high), random.nextInt(9), 1, random);
        }
        return all;
    }

    // ---- cold air

    /** One puff turned to whoever looks. */
    static void puff(Brush brush, double x, double y, double z, float yaw, int which, double wide, double clear) {
        if (clear > 0.02) piece(MIST, PUFFS, brush.copy().move(x, y, z).facing(yaw, 0, 0), which, wide, wide * 0.62, clear);
    }

    static void flake(Brush brush, double x, double y, double z, float yaw, int which, double wide, double clear) {
        if (clear > 0.02) piece(FLAKES, 3, brush.copy().move(x, y, z).facing(yaw, 0, 0), which, wide, wide, clear);
    }

    private static void piece(String look, int kinds, Brush brush, int which, double wide, double high, double clear) {
        double left = (double) Math.floorMod(which, kinds) / kinds;
        double right = left + 1.0 / kinds;
        brush.clear(clear).at(wide / 2, high / 2, 0, left, 0).at(-wide / 2, high / 2, 0, right, 0).at(-wide / 2, -high / 2, 0, right, 1).at(wide / 2, -high / 2, 0, left, 1).picture();
    }

    /** Cold that is blown out ahead: {@code flakes} is for what flies along in it. */
    static void breath(Brush brush, Effect effect, float t, float yaw, boolean flakes) {
        Random random = new Random(Double.hashCode(effect.at().x + 11 * effect.at().z));
        int many = Math.round((flakes ? 1 : 1.4F) * effect.spread());
        for (int i = 0; i < many; i++) {
            double angle = Math.toRadians(effect.yaw() + (2 * random.nextDouble() - 1) * effect.tilt() / 2);
            double goes = 0.35 + 0.75 * random.nextDouble();
            double begins = 2.5 * random.nextDouble();
            double age = (t - begins) / (BREATH - 3);
            double high = 0.25 + 1.1 * random.nextDouble();
            double wide = 0.5 + 0.5 * random.nextDouble();
            int which = random.nextInt(12);
            if (age <= 0 || age >= 1) continue;
            double far = 0.9 + (effect.size() * goes - 0.9) * Brush.out((float) (age * 1.3));
            double x = -Math.sin(angle) * far;
            double z = Math.cos(angle) * far;
            if (flakes) flake(brush, x, high + 0.5 - 0.7 * age, z, yaw, which, 0.12 + 0.08 * wide, Math.min(1, 4 * (1 - age)));
            else puff(brush, x, high * (1 - 0.35 * age) + 0.1, z, yaw, which, wide * (1 + 2.6 * age), 0.95 * Math.sin(Math.PI * Math.min(1, 0.25 + 0.75 * age)));
        }
    }

    /** What still hangs over the way of a dash. */
    static void hangs(Brush brush, Effect effect, float t, float yaw) {
        double turned = Math.toRadians(effect.yaw());
        Random random = new Random(Double.hashCode(effect.at().x + 13 * effect.at().z));
        for (double far = 0.25; far < effect.size(); far += 0.5) {
            double off = (random.nextDouble() - 0.5) * 1.2;
            puff(brush, -Math.sin(turned) * far + Math.cos(turned) * off, 0.25 + 0.7 * random.nextDouble(), Math.cos(turned) * far + Math.sin(turned) * off, yaw, random.nextInt(12), 0.9 + 0.05 * t,
                    0.8 * Mth.clamp((Flames.WAKE - t) / 12, 0, 1));
        }
    }

    // ---- on somebody

    static void draw(LevelRenderContext context, ClientLevel level, Vec3 camera, float yaw, float now) {
        float part = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Map<Entity, Bodies.On> frosted = Bodies.with(level, Lasting.FROST);
        Map<Entity, Bodies.On> frozen = Bodies.with(level, Lasting.ICE);
        List<Broken> broken = List.copyOf(BROKEN);
        if (frosted.isEmpty() && frozen.isEmpty() && broken.isEmpty()) return;
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), Pictures.solid(), (pose, buffer) -> {
            frosted.forEach((who, on) -> crystals(new Brush(pose, buffer, who.getPosition(part).subtract(camera)), who, on, part, now));
            broken.forEach(one -> pieces(new Brush(pose, buffer, one.at.subtract(camera)), one, now - one.since));
            frozen.forEach((who, on) -> block(new Brush(pose, buffer, who.getPosition(part).subtract(camera)), who, on, now));
        });
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), Pictures.type(MIST), (pose, buffer) -> {
            frosted.forEach((who, on) -> cold(new Brush(pose, buffer, who.getPosition(part).subtract(camera)), who, yaw, now, 0.35 + 0.15 * on.much(), 3));
            frozen.forEach((who, on) -> cold(new Brush(pose, buffer, who.getPosition(part).subtract(camera)), who, yaw, now, 0.9, 6));
            for (Broken one : broken) {
                float t = now - one.since;
                Random random = new Random(one.hashCode());
                for (int i = 0; i < 8; i++) {
                    double angle = i * 2.4;
                    double far = one.wide * 0.4 + 0.9 * Brush.out(t / 12);
                    puff(new Brush(pose, buffer, one.at.subtract(camera)), Math.cos(angle) * far, one.high * random.nextDouble(), Math.sin(angle) * far, yaw, i, 0.9 + 0.06 * t, 0.9 * (1 - t / BREAKS));
                }
            }
        });
    }

    /** Frost that grows on somebody: three more crystals with every heap. */
    private static void crystals(Brush brush, Entity who, Bodies.On on, float part, float now) {
        float turned = who instanceof LivingEntity living ? Mth.rotLerp(part, living.yBodyRotO, living.yBodyRot) : who.getYRot();
        Random random = new Random(who.getId() * 31L);
        double left = Mth.clamp((on.until() - now) / 10, 0, 1);
        double wide = who.getBbWidth() * 0.42;
        for (int i = 0; i < 4 * on.much(); i++) {
            double angle = Math.toRadians(turned) + i * 2.4 + 0.5 * random.nextDouble();
            double high = who.getBbHeight() * (0.12 + 0.72 * random.nextDouble());
            double large = (0.24 + 0.16 * random.nextDouble()) * Math.sqrt(who.getBbHeight() / 1.6) * left;
            Vec3 out = new Vec3(Math.cos(angle), 0.35 + 0.5 * random.nextDouble(), Math.sin(angle)).normalize();
            Vec3 foot = new Vec3(Math.cos(angle) * wide * 0.85, high, Math.sin(angle) * wide * 0.85);
            if (large > 0.03) add(new ArrayList<>(), brush, foot, out.scale(large), large * 0.26, i);
        }
    }

    private static void add(List<Spike> all, Brush brush, Vec3 foot, Vec3 way, double half, int kind) {
        add(all, foot, way, half, kind, 2, new Random(kind));
        all.forEach(spike -> spike.draw(brush));
    }

    /** The ice around whoever is frozen: a clear block with spikes at its foot. It begins to shake before it breaks. */
    private static void block(Brush brush, Entity who, Bodies.On on, float now) {
        double up = Brush.out((now - on.since()) / 4);
        double last = Mth.clamp(1 - (on.until() - now) / 8, 0, 1);
        double shakes = 0.035 * last * Math.sin(now * 3.1);
        double wide = who.getBbWidth() * 0.62 + 0.12;
        double high = who.getBbHeight() * 1.08 * up;
        Random random = new Random(who.getId() * 17L);
        Brush there = brush.copy().move(shakes, -0.05, 0);
        for (int i = 0; i < 6; i++) {
            double angle = i * Mth.TWO_PI / 6 + 0.35 * random.nextDouble();
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            double tall = high * (0.42 + 0.35 * random.nextDouble());
            new Spike(out.scale(wide * 0.85), out.scale(0.3).add(0, 1, 0).normalize().scale(tall), 0.13 + 0.14 * wide, i).draw(there);
        }
        there.copy().clear(BLOCK).block(wide, high, who.getId());
    }

    private static void cold(Brush brush, Entity who, float yaw, float now, double clear, int many) {
        for (int i = 0; i < many; i++) {
            double age = Mth.positiveModulo(now / 34 + (double) i / many, 1);
            double angle = i * 2.4 + Math.floor(now / 34 + (double) i / many) * 1.7;
            double far = who.getBbWidth() * (0.45 + 0.4 * age);
            puff(brush, Math.cos(angle) * far, 0.12 + 0.5 * who.getBbHeight() * (1 - age) * (i % 2), Math.sin(angle) * far, yaw, i, 0.55 + 0.5 * age, clear * Math.sin(Math.PI * age));
        }
    }

    /** What flies apart, and falls. */
    private static void pieces(Brush brush, Broken one, float t) {
        Random random = new Random(one.hashCode());
        double left = Mth.clamp((BREAKS - t) / 6, 0, 1);
        for (int i = 0; i < 26; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            double speed = 0.06 + 0.13 * random.nextDouble();
            double high = one.high * random.nextDouble();
            double y = Math.max(0.03, high + (0.12 + 0.12 * random.nextDouble()) * t - 0.022 * t * t);
            double far = one.wide * 0.4 + speed * t;
            double turns = random.nextDouble() * 6 + t * (0.3 + 0.4 * random.nextDouble());
            double large = (0.16 + 0.24 * random.nextDouble()) * left;
            Vec3 way = new Vec3(Math.cos(turns), Math.sin(turns * 1.3), Math.sin(turns)).normalize().scale(large);
            if (large > 0.02) new Spike(new Vec3(Math.cos(angle) * far, y, Math.sin(angle) * far).subtract(way.scale(0.5)), way, large * 0.3, i).draw(brush);
        }
    }
}
