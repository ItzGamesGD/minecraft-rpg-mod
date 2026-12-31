package dev.itzgamesgd.rpgmod.client.combat.fight;

import dev.itzgamesgd.rpgmod.combat.fight.Effect;
import dev.itzgamesgd.rpgmod.combat.fight.GroundFire;
import dev.itzgamesgd.rpgmod.combat.fight.Lasting;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Fire that burns on the ground and on enemies, and lightning that crawls over them (decision 0102). All of it is made of the same few drawn flames. */
public final class Flames {
    private static final String FIRE = "flame_fire";
    private static final String COALS = "embers_fire";
    private static final String PILLAR = "pillar_fire";
    private static final String SHOCK = "shock_lightning";
    /** Light is added to the green of the ground, so it is redder than it looks there. */
    private static final int GLOW = 0xFF6A20;
    /** How many heaps of coal lie on a square block, how many in the whole of a fire at most, and how many small flames stand around the one on each. */
    private static final double DENSE = 0.8;
    private static final int MOST = 60;
    private static final int SMALL = 2;
    /** How many ticks the way of a dash burns or crackles on. */
    static final int WAKE = 18;
    /** So near to its middle none stand: whoever has lit it would see nothing else. */
    private static final double CLEAR = 1.1;
    /** In ticks: until fire has run to its edge, and how long it takes to go out. */
    private static final float RUNS = 5;
    private static final float DIES = 10;

    /** @param when how much later than the middle it is lit, from 0 to 1; {@code phase} is where in its flicker it begins, and {@code coals} what it stands on, or null */
    private record Tongue(Vec3 at, float when, float high, int which, int phase, Floor coals) {
    }

    private record Burning(GroundFire fire, float since, List<Tongue> tongues) {
    }

    private static final List<Burning> BURNING = new ArrayList<>();
    /** Until when something is seen on somebody. */
    private static final Map<Integer, Map<String, Float>> ON = new HashMap<>();

    private Flames() {
    }

    static void clear() {
        BURNING.clear();
        ON.clear();
    }

    static void on(Lasting lasting) {
        Map<String, Float> looks = ON.computeIfAbsent(lasting.entity(), id -> new HashMap<>());
        if (lasting.ticks() == 0) looks.remove(lasting.look());
        else looks.put(lasting.look(), FightEffects.now() + lasting.ticks());
    }

    /** Whether somebody's weapon waits for its next blow. */
    public static boolean charged(int entity) {
        Float until = ON.getOrDefault(entity, Map.of()).get(Lasting.BLADE);
        return until != null && FightEffects.now() < until;
    }

    static void add(ClientLevel level, GroundFire fire) {
        Random random = new Random(Double.hashCode(fire.at().x * 31 + fire.at().z));
        double half = Math.toRadians(fire.angle() / 2);
        int many = (int) Math.min(MOST, DENSE * half * fire.reach() * fire.reach());
        List<Tongue> tongues = new ArrayList<>();
        for (int i = 0; i < many; i++) {
            double far = Math.sqrt(random.nextDouble()) * fire.reach();
            double angle = Math.toRadians(fire.yaw()) + (2 * random.nextDouble() - 1) * half;
            if (far < CLEAR) continue;
            double x = fire.at().x - Math.sin(angle) * far;
            double z = fire.at().z + Math.cos(angle) * far;
            double y = GroundMarks.ground(level, x, fire.at().y, z);
            if (Double.isNaN(y)) continue;
            Vec3 at = new Vec3(x, y, z);
            float when = (float) (far / fire.reach());
            // Smaller towards its edge.
            double high = (1 + 0.5 * random.nextDouble()) * (1.1 - 0.35 * when);
            tongues.add(new Tongue(at, when, (float) high, random.nextInt(2), random.nextInt(8), new Floor(level, at, 0.6 + 0.25 * random.nextDouble(), random.nextInt(8))));
            for (int small = 0; small < SMALL; small++) {
                Vec3 beside = at.add(random.nextDouble() - 0.5, 0, random.nextDouble() - 0.5);
                tongues.add(new Tongue(beside, when, (float) (high * (0.4 + 0.2 * random.nextDouble())), 2, random.nextInt(8), null));
            }
        }
        BURNING.add(new Burning(fire, FightEffects.now(), tongues));
    }

    static void tick(ClientLevel level) {
        float now = FightEffects.now();
        BURNING.removeIf(one -> now - one.since > one.fire.ticks());
        ON.entrySet().removeIf(one -> {
            Entity who = level.getEntity(one.getKey());
            one.getValue().values().removeIf(until -> now > until);
            return one.getValue().isEmpty() || who == null || !who.isAlive();
        });
    }

    /** @param yaw where whoever looks looks */
    static void draw(LevelRenderContext context, ClientLevel level, Vec3 camera, float yaw, float now) {
        if (BURNING.isEmpty() && ON.isEmpty()) return;
        List<Burning> burning = List.copyOf(BURNING);
        Map<Entity, Map<String, Float>> on = new HashMap<>();
        ON.forEach((id, looks) -> {
            Entity who = level.getEntity(id);
            if (who != null) on.put(who, Map.copyOf(looks));
        });
        float part = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        if (!burning.isEmpty()) {
            context.submitNodeCollector().submitCustomGeometry(context.poseStack(), FightEffects.LIGHT, (pose, buffer) -> each(burning, now, (tongue, size) -> {
                // The ground shines around it.
                if (tongue.coals != null) tongue.coals.shine(new Brush(pose, buffer, tongue.at.subtract(camera)), GLOW, 0.5 * size / tongue.high);
            }));
            context.submitNodeCollector().submitCustomGeometry(context.poseStack(), Pictures.type(COALS), (pose, buffer) -> {
                for (Burning one : burning) {
                    for (int i = 0; i < one.tongues.size(); i++) {
                        Tongue tongue = one.tongues.get(i);
                        float age = now - one.since;
                        // The outer ones have burnt out first, and all of them later than their flames.
                        if (tongue.coals == null || age < tongue.when * RUNS || age > one.fire.ticks() - 4 * tongue.when - tongue.phase * 0.4F) continue;
                        tongue.coals.lay(new Brush(pose, buffer, tongue.at.subtract(camera)), COALS, Pictures.coal(i, (int) (now * 0.2F) + tongue.phase), 0.0004 * i);
                    }
                }
            });
        }
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), Pictures.type(FIRE), (pose, buffer) -> {
            Consumer<Flame> put = flame -> Pictures.upright(FIRE, new Brush(pose, buffer, flame.at.subtract(camera)).facing(yaw, 0, 0), flame.frame, flame.high);
            each(burning, now, (tongue, size) -> put.accept(new Flame(tongue.at, Pictures.flame(tongue.which, (int) (now * 0.7F) + tongue.phase), size)));
            on.forEach((who, looks) -> {
                if (!looks.containsKey(Lasting.BURN)) return;
                Vec3 feet = who.getPosition(part);
                float left = Mth.clamp((looks.get(Lasting.BURN) - now) / DIES, 0, 1);
                float high = Mth.clamp(0.42F * who.getBbHeight(), 0.45F, 1.3F) * (0.4F + 0.6F * left);
                for (int i = 0; i < 5; i++) {
                    double angle = who.getId() + i * 2.4;
                    double far = who.getBbWidth() * 0.45;
                    put.accept(new Flame(feet.add(Math.cos(angle) * far, who.getBbHeight() * (0.05 + 0.15 * i), Math.sin(angle) * far), Pictures.flame(i, (int) (now * 0.7F) + 3 * i), high * (1 - 0.1F * i)));
                }
            });
        });
        if (on.values().stream().anyMatch(looks -> looks.containsKey(Lasting.SHOCK))) context.submitNodeCollector().submitCustomGeometry(context.poseStack(), Pictures.type(SHOCK), (pose, buffer) -> on.forEach((who, looks) -> {
            if (!looks.containsKey(Lasting.SHOCK)) return;
            float high = Math.max(1.1F, who.getBbHeight() * 1.15F);
            Brush brush = new Brush(pose, buffer, who.getPosition(part).add(0, -0.04 * high, 0).subtract(camera)).facing(yaw, 0, 0).before(0.9F);
            Pictures.upright(SHOCK, brush, (int) (now * 0.8F) + who.getId(), high);
        }));
    }

    private record Flame(Vec3 at, int frame, float high) {
    }

    private interface Lit {
        void draw(Tongue tongue, float size);
    }

    /** Every tongue on the ground, as high as it is now. */
    private static void each(List<Burning> burning, float now, Lit lit) {
        for (Burning one : burning) {
            float age = now - one.since;
            for (Tongue tongue : one.tongues) {
                float up = Mth.clamp((age - tongue.when * RUNS) / 3, 0, 1);
                // Those at the edge go out first.
                float dies = Math.min(DIES, one.fire.ticks() * 0.5F);
                float left = Mth.clamp((one.fire.ticks() - tongue.when * dies * 0.4F - age) / (dies * 0.6F), 0, 1);
                float size = tongue.high * up * left;
                if (size > 0.08F) lit.draw(tongue, size);
            }
        }
    }

    // ---- what is over in a moment

    /** Tongues that run around somebody, higher and farther out. Close around whoever looks they stay down, or they would hide what is ahead. */
    static void whirl(Brush brush, Effect effect, float t, float yaw, boolean own) {
        boolean low = own && effect.size() < 2;
        int many = Math.round(effect.spread());
        float grown = Brush.out(t / 10);
        float left = Mth.clamp((16 - t) / 5, 0, 1);
        for (int i = 0; i < many; i++) {
            double angle = i * 2.4 - t * 0.62;
            double far = effect.size() * (0.4 + 0.6 * grown) * (0.75 + 0.25 * (i % 3) / 2.0);
            double high = low ? 0 : 0.7 * grown * i / many;
            Pictures.upright(FIRE, brush.copy().move(Math.cos(angle) * far, high, Math.sin(angle) * far).facing(yaw, 0, 0), Pictures.flame(i, (int) t + 3 * i), (low ? 0.5F : 0.7F + 0.12F * (i % 4)) * Math.min(1, t / 2) * left);
        }
    }

    /** Pillars all around, some a little later than others. */
    static void pillars(Brush brush, ClientLevel level, Effect effect, float t, float yaw) {
        Random random = new Random(Double.hashCode(effect.at().x + 7 * effect.at().z));
        int many = Math.round(effect.spread());
        for (int i = 0; i < many; i++) {
            double angle = i * 2.4 + random.nextDouble() * 0.5;
            double far = effect.size() * Math.sqrt((i + 1.6) / (many + 0.6));
            float at = t - 3 * random.nextFloat();
            float high = 3 + 1.2F * random.nextFloat();
            double x = Math.cos(angle) * far;
            double z = Math.sin(angle) * far;
            double y = GroundMarks.ground(level, effect.at().x + x, effect.at().y, effect.at().z + z);
            if (at < 0 || at >= Pictures.life(PILLAR) || Double.isNaN(y)) continue;
            Pictures.upright(PILLAR, brush.copy().move(x, y - effect.at().y, z).facing(yaw, 0, 0), (int) at, high);
        }
    }

    /** What stands on along the way of a dash, turned to whoever looks: from behind the way itself is only seen from its end. */
    static void wake(Brush brush, Effect effect, float t, float yaw) {
        boolean fire = effect.look().equals(FIRE);
        double apart = fire ? 0.3 : 0.75;
        double turned = Math.toRadians(effect.yaw());
        Random random = new Random(Double.hashCode(effect.at().x + 5 * effect.at().z));
        for (double far = apart / 2; far < effect.size(); far += apart) {
            double side = (random.nextDouble() - 0.5) * (fire ? 0.9 : 0.5);
            float high = fire ? 0.55F + 0.5F * random.nextFloat() : 1.7F;
            float left = Math.min(1, t / 2 + 0.4F) * Mth.clamp((WAKE - t) / 9, 0, 1);
            int which = random.nextInt(24);
            // Flames sink away together, and one spark after the other goes out.
            boolean out = t > WAKE * (0.45F + 0.4F * random.nextFloat());
            if (fire ? high * left < 0.12F : out) continue;
            Brush there = brush.copy().move(-Math.sin(turned) * far + Math.cos(turned) * side, 0, Math.cos(turned) * far + Math.sin(turned) * side).facing(yaw, 0, 0);
            Pictures.upright(effect.look(), there, fire ? Pictures.flame(which, (int) t + which) : (int) t + which, fire ? high * left : high);
        }
    }
}
