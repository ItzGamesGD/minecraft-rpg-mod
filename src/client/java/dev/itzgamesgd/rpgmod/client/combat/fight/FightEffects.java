package dev.itzgamesgd.rpgmod.client.combat.fight;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.itzgamesgd.rpgmod.combat.fight.Effect;
import dev.itzgamesgd.rpgmod.combat.fight.GroundField;
import dev.itzgamesgd.rpgmod.combat.fight.GroundMark;
import dev.itzgamesgd.rpgmod.combat.fight.Lasting;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Draws every {@link Effect} for the moment it lasts, and knows what time it is for the others here. */
public final class FightEffects {
    private static final int WHITE = 0xFFFFFF;
    /** The light of the game's lightning, except that it hides nothing: what lies over each other here only becomes brighter. */
    static final RenderType LIGHT = RenderType.create("rpgmod_light", RenderSetup.builder(RenderPipelines.register(RenderPipeline.builder(RenderPipelines.LIGHTNING_SNIPPET)
            .withLocation(RpgIds.id("pipeline/light")).withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
            .withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false)).build())).setOitPipelines(RenderPipelines.OIT_LIGHTNING).createRenderSetup());

    /** How bright the light is that goes with a picture. */
    private static final float GLOW = 0.4F;
    /** And how bright the ground, where something runs out over it. */
    private static final float SHINE = 0.45F;

    /** @param off from its owner to it, for one that goes with them; {@code floor} is where it lies, if it lies on the ground */
    private record Seen(Effect effect, float since, Vec3 off, Floor floor) {
    }

    /** How far behind whoever dashes the streaks beside them begin, in blocks. */
    private static final double BEHIND = 2.2;
    /** What goes past a camera behind the player ends this far from it, and not with an edge. */
    private static final double PASSES = 0.9;

    private static final List<Seen> SEEN = new ArrayList<>();
    private static ClientLevel level;
    private static int ticks;

    private FightEffects() {
    }

    public static void install() {
        ClientPlayNetworking.registerGlobalReceiver(Effect.TYPE, (effect, context) -> begin(effect));
        ClientPlayNetworking.registerGlobalReceiver(GroundMark.TYPE, (mark, context) -> {
            in(context.client().level);
            GroundMarks.add(mark);
        });
        ClientPlayNetworking.registerGlobalReceiver(GroundField.TYPE, (field, context) -> {
            in(context.client().level);
            if (level == null) return;
            if (field.look().equals(GroundField.FIRE)) Flames.add(level, field);
            else Colds.add(level, field);
        });
        ClientPlayNetworking.registerGlobalReceiver(Lasting.TYPE, (lasting, context) -> {
            in(context.client().level);
            if (level != null) Bodies.on(level, lasting);
        });
        ClientTickEvents.END_LEVEL_TICK.register(now -> {
            in(now);
            if (!now.tickRateManager().runsNormally()) return;
            ticks++;
            SEEN.removeIf(seen -> ticks - seen.since > Math.max(life(seen.effect.kind()), Pictures.life(seen.effect.look())));
            GroundMarks.tick(now);
            Bodies.tick(now);
            Flames.tick();
            Colds.tick();
            Ices.tick();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> in(null));
        LevelRenderEvents.COLLECT_SUBMITS.register(FightEffects::draw);
    }

    /** Nothing goes along into another world. */
    private static void in(ClientLevel now) {
        if (now == level) return;
        level = now;
        SEEN.clear();
        GroundMarks.clear();
        Bodies.clear();
        Flames.clear();
        Colds.clear();
        Ices.clear();
        Impacts.clear();
    }

    /** In ticks. It stands still while the game does. */
    static float now() {
        return ticks + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    private static float life(Effect.Kind kind) {
        return switch (kind) {
            case WAVE -> 3;
            case HIT -> 5;
            case BOLT -> 6;
            case HEAVY_HIT -> 7;
            case THRUST, SLASH, PARRY, TRAIL -> 8;
            case SLAM, GLINT, VANISH -> 10;
            case PIERCE -> 11;
            case FALLS -> 12;
            case RUSH -> 14;
            case WAKE -> Flames.WAKE;
            case GROUND -> 27;
            case WHIRL, PILLARS -> 16;
            case SPIKES -> Ices.SPIKES;
            case BREATH -> Ices.BREATH;
            case VORTEX -> Winds.VORTEX;
            case GALE -> Winds.GALE;
        };
    }

    /** One that the client thinks of by itself. */
    public static void show(Effect effect) {
        begin(effect);
    }

    private static void begin(Effect effect) {
        in(Minecraft.getInstance().level);
        LocalPlayer player = Minecraft.getInstance().player;
        if (level == null || player == null) return;
        Entity owner = level.getEntity(effect.entity());
        SEEN.add(new Seen(effect, now(), owner == null ? Vec3.ZERO : effect.at().subtract(owner.position()),
                effect.kind() == Effect.Kind.GROUND && Pictures.has(effect.look()) ? new Floor(level, effect.at(), Pictures.half(effect.look(), effect.size()), Double.hashCode(effect.at().x * 31 + effect.at().z) >> 8) : null));
        Vec3 at = effect.at();
        boolean mine = effect.by() == player.getId();
        switch (effect.kind()) {
            case HIT -> {
                Impacts.struck(effect.entity(), false, effect.yaw());
                if (mine) Impacts.hold(1.2F);
                sparks(ParticleTypes.CRIT, at, 4, 0.25);
            }
            case HEAVY_HIT -> {
                Impacts.struck(effect.entity(), true, effect.yaw());
                if (mine) {
                    Impacts.hold(2.4F);
                    Impacts.shake(0.5F, 5);
                }
                sparks(ParticleTypes.CRIT, at, 12, 0.45);
            }
            case PARRY -> {
                Impacts.struck(effect.entity(), true, effect.yaw());
                if (mine) Impacts.shake(0.8F, 6);
                sparks(ParticleTypes.ELECTRIC_SPARK, at, 14, 0.5);
            }
            case SLAM -> {
                float near = 1 - (float) at.distanceTo(player.position()) / 14;
                if (near > 0) Impacts.shake(1.5F * near * Math.min(1, effect.size() / 2.5F), 9);
                dust(at, effect.size());
            }
            case VANISH -> {
                sparks(ParticleTypes.WITCH, at.add(0, effect.size() / 2, 0), 12, 0.2);
                // Or it would be seen on its way there, right through whoever is in between.
                if (owner != null) {
                    owner.getInterpolation().cancel();
                    owner.snapTo(at);
                }
            }
            default -> {
            }
        }
    }

    private static void sparks(ParticleOptions kind, Vec3 at, int many, double speed) {
        for (int i = 0; i < many; i++) {
            Vec3 way = new Vec3(level.getRandom().nextGaussian(), level.getRandom().nextGaussian() * 0.6 + 0.4, level.getRandom().nextGaussian()).normalize().scale(speed);
            level.addParticle(kind, at.x, at.y, at.z, way.x, way.y, way.z);
        }
    }

    /** The ground flies up where something heavy has met it. */
    private static void dust(Vec3 at, float reach) {
        int many = Math.round(14 * reach);
        for (int i = 0; i < many; i++) {
            double angle = 2 * Math.PI * (i + level.getRandom().nextDouble()) / many;
            double far = reach * (0.4 + 0.6 * level.getRandom().nextDouble());
            double x = at.x + Math.cos(angle) * far;
            double z = at.z + Math.sin(angle) * far;
            double y = GroundMarks.ground(level, x, at.y, z);
            if (Double.isNaN(y)) continue;
            BlockState ground = level.getBlockState(BlockPos.containing(x, y - 0.1, z));
            if (ground.isAir()) continue;
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), x, y + 0.1, z, Math.cos(angle) * 0.2, 0.25 + 0.2 * level.getRandom().nextDouble(), Math.sin(angle) * 0.2);
        }
    }

    private static void draw(LevelRenderContext context) {
        if (level == null || level != Minecraft.getInstance().level) return;
        Vec3 camera = context.levelState().cameraRenderState.pos;
        Quaternionf screen = new Quaternionf(context.levelState().cameraRenderState.orientation);
        GroundMarks.draw(context, camera, now());
        float facing = yaw(screen);
        Ices.draw(context, level, camera, facing, now());
        Colds.draw(context, camera, facing, now());
        Flames.draw(context, level, camera, facing, now());
        Winds.draw(context, level, camera, now());
        if (SEEN.isEmpty()) return;
        List<Seen> all = List.copyOf(SEEN);
        float now = now();
        // What somebody does themselves they have to see, however near and large the one is whom they fight.
        LocalPlayer player = Minecraft.getInstance().player;
        int self = player == null ? -1 : player.getId();
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), LIGHT, (pose, buffer) -> {
            for (Seen seen : all) {
                Effect effect = seen.effect;
                float t = now - seen.since;
                float left = 1 - t / life(effect.kind());
                if (t < 0 || left <= 0) continue;
                boolean mine = effect.by() == self;
                Brush brush = new Brush(pose, buffer, at(seen).subtract(camera));
                switch (effect.kind()) {
                    case SLASH -> {
                        // Around a picture there is only a glow. A ring grows, which the light does not, and the plain one is as it was given.
                        if (!Pictures.has(effect.look())) slash(brush.facing(effect.yaw(), effect.pitch(), effect.tilt()), effect, t, left);
                        else if (!effect.look().equals("wide_slash") && !effect.look().startsWith("ring")) slash(brush.facing(effect.yaw(), effect.pitch(), effect.tilt()), effect, t, GLOW * left);
                    }
                    case WAVE -> {
                        if (!Pictures.has(effect.look())) wave(brush.facing(effect.yaw(), effect.pitch(), 0), effect, t);
                    }
                    case THRUST -> thrust(brush.facing(effect.yaw(), effect.pitch(), 0), effect, t, Pictures.has(effect.look()) ? GLOW * left : left);
                    case SLAM -> slam(brush, effect, t, left);
                    case FALLS -> falls(brush, effect, t);
                    case GLINT -> glint(brush.towards(screen), effect, t, left);
                    case HIT, HEAVY_HIT -> hit(brush.towards(screen).before(mine ? 0.7F : 1), effect, t, Pictures.has(effect.look()) ? GLOW * left : left, seen.hashCode());
                    case PARRY -> parry(brush.towards(screen).before(mine ? 0.4F : 1), effect, t, left);
                    case VANISH -> vanish(brush.facing(facing, 0, 0), effect, t, left);
                    case GROUND -> {
                        float life = Pictures.life(effect.look());
                        if (seen.floor != null) seen.floor.shine(brush, effect.color(), SHINE * Mth.clamp(1.4F * (1 - t / life), 0, 1));
                    }
                    case TRAIL, BOLT, WHIRL, PILLARS, RUSH, PIERCE, WAKE, SPIKES, BREATH, VORTEX, GALE -> {
                    }
                }
            }
        });
        // Before what is clear, or it would hide it.
        if (all.stream().anyMatch(FightEffects::solid)) context.submitNodeCollector().submitCustomGeometry(context.poseStack(), Pictures.solid(), (pose, buffer) -> all.stream().filter(FightEffects::solid).forEach(seen -> {
            List<Ices.Spike> spikes = seen.effect.kind() == Effect.Kind.SPIKES ? Ices.spikes(level, seen.effect, now - seen.since) : Ices.beside(level, seen.effect, now - seen.since);
            spikes.forEach(spike -> spike.draw(new Brush(pose, buffer, seen.effect.at().subtract(camera))));
        }));
        if (all.stream().anyMatch(seen -> seen.effect.kind() == Effect.Kind.BREATH)) context.submitNodeCollector().submitCustomGeometry(context.poseStack(), Pictures.type(Ices.FLAKES), (pose, buffer) -> {
            for (Seen seen : all) {
                if (seen.effect.kind() == Effect.Kind.BREATH) Ices.breath(new Brush(pose, buffer, seen.effect.at().subtract(camera)), seen.effect, now - seen.since, facing, true);
            }
        });
        boolean eyes = Minecraft.getInstance().options.getCameraType().isFirstPerson();
        all.stream().map(seen -> seen.effect.look()).filter(FightEffects::drawn).distinct().forEach(look -> context.submitNodeCollector().submitCustomGeometry(context.poseStack(), Pictures.type(look), (pose, buffer) -> {
            for (Seen seen : all) {
                if (!seen.effect.look().equals(look)) continue;
                Effect effect = seen.effect;
                Brush brush = new Brush(pose, buffer, at(seen).subtract(camera));
                float t = now - seen.since;
                boolean own = eyes && effect.entity() == self;
                if (!own && (effect.kind() == Effect.Kind.RUSH || effect.kind() == Effect.Kind.TRAIL)) brush.thins(PASSES);
                switch (effect.kind()) {
                    case WHIRL -> Flames.whirl(brush, effect, t, facing, own);
                    case PILLARS -> Flames.pillars(brush, level, effect, t, facing);
                    case WAKE -> {
                        switch (look) {
                            case Winds.THREADS -> Winds.wake(brush, effect, t);
                            case Ices.MIST -> Ices.hangs(brush, effect, t, facing);
                            default -> Flames.wake(brush, effect, t, facing);
                        }
                    }
                    case BREATH -> Ices.breath(brush, effect, t, facing, false);
                    case VORTEX -> Winds.vortex(brush, effect, t);
                    case GALE -> Winds.gale(brush, effect, t);
                    case RUSH -> rush(brush.facing(effect.yaw(), effect.pitch(), 0), effect, t);
                    case PIERCE -> pierce(brush.facing(effect.yaw(), effect.pitch(), 0), effect, t);
                    case GROUND -> {
                        if (t < Pictures.life(look)) seen.floor.lay(brush, look, Pictures.laid(look, t), 0.01);
                    }
                    case WAVE -> {
                        // One that lies flat twice, leaning to both sides, or whoever has thrown it would see it from its edge.
                        for (float leans : effect.tilt() == 0 ? new float[] {-14, 14} : new float[] {effect.tilt()}) {
                            Pictures.draw(look, brush.copy().facing(effect.yaw(), effect.pitch(), leans).ahead(effect.spread() * (Math.min(1, t) - 1)), t, effect.size(), 0, effect.at(), effect.yaw());
                        }
                    }
                    // A little nearer than the light behind it.
                    case HIT, HEAVY_HIT -> Pictures.draw(look, brush.towards(screen).before(effect.by() == self ? 0.66F : 0.98F), t, 1, effect.tilt(), effect.at(), effect.yaw());
                    default -> Pictures.draw(look, brush.facing(effect.yaw(), effect.pitch(), effect.tilt()), t, effect.size(), effect.tilt(), effect.at(), effect.yaw());
                }
            }
        }));
    }

    /** Whether its picture is one of those here: threads of air and puffs of mist are drawn as many small pieces. */
    private static boolean drawn(String look) {
        return Pictures.has(look) || look.equals(Winds.THREADS) || look.equals(Ices.MIST);
    }

    private static boolean solid(Seen seen) {
        return seen.effect.kind() == Effect.Kind.SPIKES || seen.effect.kind() == Effect.Kind.WAKE && seen.effect.look().equals(Ices.MIST);
    }

    private static Vec3 at(Seen seen) {
        // A drawn blade goes with whoever swings it: in the middle of a dash it would be left behind.
        boolean along = switch (seen.effect.kind()) {
            case GLINT, WHIRL, RUSH, GALE -> true;
            case SLASH, THRUST -> Pictures.has(seen.effect.look());
            default -> false;
        };
        Entity owner = along ? level.getEntity(seen.effect.entity()) : null;
        return owner == null ? seen.effect.at() : owner.getPosition(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false)).add(seen.off);
    }

    private static float yaw(Quaternionf screen) {
        var ahead = screen.transform(new org.joml.Vector3f(0, 0, 1));
        return (float) Math.toDegrees(Math.atan2(-ahead.x, ahead.z));
    }

    /** A crescent that runs through the air, bright where the blade goes, wide in its middle and pointed at its ends. */
    private static void slash(Brush brush, Effect effect, float t, float left) {
        // Below 0 it goes the other way around.
        float side = effect.tilt() < 0 ? -1 : 1;
        // All around somebody is a lot of it.
        if (effect.spread() >= 360) left *= 0.8F;
        crescent(brush, effect.color(), side * effect.spread() / 2 * Mth.DEG_TO_RAD, effect.size(), Mth.clamp((t - 2) / 7, 0, 0.95F), Brush.out(t / 3), left);
    }

    /**
     * @param half how far it goes to either side, in radians; below 0 it begins at the other one
     * @param tail from where on it is seen, and {@code head} up to where, from 0 to 1
     */
    private static void crescent(Brush brush, int color, float half, double reach, float tail, float head, float left) {
        int parts = Math.max(8, Math.round(Math.abs(half) * Mth.RAD_TO_DEG / 3.5F));
        int edge = Brush.lighter(color, 0.75F);
        boolean round = Math.abs(half) >= Mth.PI;
        boolean whole = tail <= 0 && head >= 1;
        for (int i = 0; i < parts; i++) {
            float before = (float) i / parts;
            float after = (float) (i + 1) / parts;
            float a = Mth.lerp(before, tail, head);
            float b = Mth.lerp(after, tail, head);
            // It is pointed at its head as well, wherever that is.
            double wa = (round ? 1 : Math.pow(Mth.sin(Mth.PI * a), 0.7)) * Math.sqrt(Math.min(1, (1 - before) / 0.2));
            double wb = (round ? 1 : Math.pow(Mth.sin(Mth.PI * b), 0.7)) * Math.sqrt(Math.min(1, (1 - after) / 0.2));
            // What was drawn last is the brightest, or its middle if all of it is there. Around somebody that is behind them, and the rest has to be seen as well.
            double sa = (whole ? Mth.sin(Mth.PI * a) : round ? Math.sqrt(before) : before) * left;
            double sb = (whole ? Mth.sin(Mth.PI * b) : round ? Math.sqrt(after) : after) * left;
            double xa = Math.sin((2 * a - 1) * half);
            double za = Math.cos((2 * a - 1) * half);
            double xb = Math.sin((2 * b - 1) * half);
            double zb = Math.cos((2 * b - 1) * half);
            for (double wide : new double[] {-0.42, 0.62}) {
                double ra = reach * (1 + wide * wa);
                double rb = reach * (1 + wide * wb);
                double how = wide < 0 ? 0.8 : 0.45;
                brush.to(xa * reach, 0, za * reach, how * sa).to(xb * reach, 0, zb * reach, how * sb).to(xb * rb, 0, zb * rb, 0).to(xa * ra, 0, za * ra, 0).fill(color);
            }
            // Seen from the side there is only its height.
            double ha = 0.15 * reach * wa;
            double hb = 0.15 * reach * wb;
            for (int up = -1; up <= 1; up += 2) {
                brush.to(xa * reach, 0, za * reach, sa).to(xb * reach, 0, zb * reach, sb).to(xb * reach, hb * up, zb * reach, 0).to(xa * reach, ha * up, za * reach, 0).fill(color);
                brush.to(xa * reach, 0, za * reach, sa).to(xb * reach, 0, zb * reach, sb).to(xb * reach, 0.25 * hb * up, zb * reach, 0).to(xa * reach, 0.25 * ha * up, za * reach, 0).fill(edge);
            }
        }
    }

    /** The same crescent, whole and flying: every tick there is a new one a little farther on, and what is left of the last. */
    private static void wave(Brush brush, Effect effect, float t) {
        crescent(brush.ahead(effect.spread() * (Math.min(1, t) - 1) - effect.size()), effect.color(), 1.3F, effect.size(), 0, 1, t < 1 ? 1 : 0.45F * (1 - (t - 1) / 2));
    }

    /** A narrow blade of light straight ahead. */
    private static void thrust(Brush brush, Effect effect, float t, float left) {
        double tip = 0.6 + (effect.size() - 0.6) * Brush.out(t / 2.5F);
        double from = 0.4 + (tip - 0.4) * 0.6 * Brush.out((t - 2) / 5);
        double wide = 0.3 * effect.spread() * left;
        double middle = Mth.lerp(0.35, from, tip);
        for (int turn = 0; turn < 2; turn++) {
            double x = turn == 0 ? 1 : 0;
            double y = 1 - x;
            for (double size : new double[] {1, 0.35}) {
                brush.to(0, 0, from, 0).to(x * wide * size, y * wide * size, middle, 0.4 * left).to(0, 0, tip, left).to(-x * wide * size, -y * wide * size, middle, 0.4 * left)
                        .fill(size == 1 ? effect.color() : WHITE);
            }
        }
    }

    /** They begin wide apart behind whoever dashes and meet ahead of them: from behind and from their own eyes they all point where the blow goes. */
    private static void rush(Brush brush, Effect effect, float t) {
        for (int i = 0; i < 5; i++) {
            double angle = Math.PI * (0.02 + 0.24 * i);
            // None right over whoever looks.
            Vec3 way = new Vec3(Math.cos(angle), -0.75 * Math.sin(angle), 0);
            Pictures.ribbon(effect.look(), brush, (int) Math.floor((t - 0.6F * (i % 3)) / 1.5F), way.scale(1.15).add(0, 0, -BEHIND), way.scale(0.2).add(0, 0, effect.size()), 0.3);
        }
    }

    /** Two rings across the way of the blade, the second a moment later and larger, and nothing in their middle. */
    private static void pierce(Brush brush, Effect effect, float t) {
        for (int i = 0; i < 2; i++) Pictures.across(effect.look(), brush.copy().ahead(effect.size() * (0.4 + 0.45 * i)), (int) Math.floor(t - 1.5F * i), 0.95 + 0.6 * i);
    }

    /** A wave that runs over the ground from where it was struck. */
    private static void slam(Brush brush, Effect effect, float t, float left) {
        if (effect.color() == 0) return;
        int parts = 40;
        double out = effect.size() * (0.2 + 1.0 * Brush.out(t / 8));
        double in = Math.max(0, out - 0.35 * effect.size() * left - 0.15);
        double[] heights = new double[parts + 1];
        for (int i = 0; i <= parts; i++) {
            double angle = 2 * Math.PI * i / parts;
            double ground = GroundMarks.ground(level, effect.at().x + Math.cos(angle) * out, effect.at().y, effect.at().z + Math.sin(angle) * out);
            heights[i] = Double.isNaN(ground) ? 0.05 : ground - effect.at().y + 0.05;
        }
        double strength = 0.9 * left;
        for (int i = 0; i < parts; i++) {
            double a = 2 * Math.PI * i / parts;
            double b = 2 * Math.PI * (i + 1) / parts;
            double y = Math.max(heights[i], heights[i + 1]);
            brush.to(Math.cos(a) * out, y, Math.sin(a) * out, strength).to(Math.cos(b) * out, y, Math.sin(b) * out, strength)
                    .to(Math.cos(b) * in, y, Math.sin(b) * in, 0).to(Math.cos(a) * in, y, Math.sin(a) * in, 0).fill(effect.color());
            double high = y + 0.55 * left;
            brush.to(Math.cos(a) * out, y, Math.sin(a) * out, 0.6 * strength).to(Math.cos(b) * out, y, Math.sin(b) * out, 0.6 * strength)
                    .to(Math.cos(b) * out * 1.05, high, Math.sin(b) * out * 1.05, 0).to(Math.cos(a) * out * 1.05, high, Math.sin(a) * out * 1.05, 0).fill(effect.color());
        }
        // Brightest in the middle, or its sides would be seen as edges.
        if (t < 3) for (int i = 0; i < 4; i++) {
            double wide = effect.size() * 0.25;
            double x = Math.cos(Math.PI / 2 * i) * wide;
            double z = Math.sin(Math.PI / 2 * i) * wide;
            brush.to(0, 0, 0, 0.7 * (1 - t / 3)).to(x, 0, z, 0).to(x, 1.6, z, 0).to(0, 1.6, 0, 0).fill(WHITE);
        }
    }

    /** As far as it will reach, and how long until then. Nothing of it is red: it is no danger to whoever sees it. */
    private static void falls(Brush brush, Effect effect, float t) {
        double there = Math.min(1, t / 3) * Mth.clamp((12 - t) / 2, 0, 1);
        circle(brush, effect, effect.size(), 0.16, 0.7 * there);
        circle(brush, effect, Math.max(0.3, effect.size() * (1 - t / 10)), 0.5, 0.45 * there);
    }

    /** Laid over the ground. */
    private static void circle(Brush brush, Effect effect, double out, double wide, double strength) {
        int parts = 48;
        double in = Math.max(0, out - wide);
        for (int i = 0; i < parts; i++) {
            double a = 2 * Math.PI * i / parts;
            double b = 2 * Math.PI * (i + 1) / parts;
            double ground = GroundMarks.ground(level, effect.at().x + Math.cos((a + b) / 2) * out, effect.at().y, effect.at().z + Math.sin((a + b) / 2) * out);
            if (Double.isNaN(ground)) continue;
            double y = ground - effect.at().y + 0.06;
            brush.to(Math.cos(a) * out, y, Math.sin(a) * out, strength).to(Math.cos(b) * out, y, Math.sin(b) * out, strength)
                    .to(Math.cos(b) * in, y, Math.sin(b) * in, 0).to(Math.cos(a) * in, y, Math.sin(a) * in, 0).fill(effect.color());
            brush.to(Math.cos(a) * out, y, Math.sin(a) * out, 0.5 * strength).to(Math.cos(b) * out, y, Math.sin(b) * out, 0.5 * strength)
                    .to(Math.cos(b) * out, y + 0.35, Math.sin(b) * out, 0).to(Math.cos(a) * out, y + 0.35, Math.sin(a) * out, 0).fill(effect.color());
        }
    }

    /** A star that flares up on a weapon. */
    private static void glint(Brush brush, Effect effect, float t, float left) {
        double how = Brush.out(t / 2.5F) * Math.min(1, left * 1.6);
        double turn = 0.25 + t * 0.03;
        double size = brush.fits(effect.size());
        brush.glow(0.75 * size * how, effect.color(), 0.55 * how);
        for (int i = 0; i < 8; i++) {
            double far = size * how * (i % 2 == 0 ? 1.15 : 0.5);
            brush.ray(turn + i * Math.PI / 4, 0, far, 0.07 * size, effect.color(), how);
            brush.ray(turn + i * Math.PI / 4, 0, far * 0.6, 0.03 * size, WHITE, how);
        }
    }

    /** Splinters of light from where it met. A strong one tears right through. A ring only a parry has. */
    private static void hit(Brush brush, Effect effect, float t, float left, int seed) {
        boolean strong = effect.kind() == Effect.Kind.HEAVY_HIT;
        Random random = new Random(seed);
        int rays = strong ? 12 : 7;
        float grown = Brush.out(t / 2);
        double size = brush.fits(effect.size());
        if (t < 2.5F) brush.glow(size * (strong ? 0.6 : 0.4), WHITE, 0.8 * (1 - t / 2.5F));
        for (int i = 0; i < rays; i++) {
            double angle = 2 * Math.PI * (i + 0.7 * random.nextDouble()) / rays;
            double far = size * (0.55 + 0.6 * random.nextDouble());
            brush.ray(angle, far * 0.75 * Brush.out((t - 0.5F) / 6), far * grown, 0.05 * size * left + 0.01, i % 3 == 0 ? WHITE : effect.color(), left);
        }
        if (!strong) return;
        double way = -0.6 + 1.2 * random.nextDouble();
        for (int i = 0; i < 2; i++) {
            brush.ray(way + i * Math.PI, 0, 1.7 * size * grown, 0.1 * size * left, effect.color(), left);
            brush.ray(way + i * Math.PI, 0, 1.3 * size * grown, 0.04 * size * left, WHITE, left);
        }
    }

    private static void parry(Brush brush, Effect effect, float t, float left) {
        double size = brush.fits(effect.size());
        brush.ring(size * (0.15 + 0.85 * Brush.out(t / 6)), 0.3 * left, effect.color(), left);
        if (t < 3) brush.glow(0.7 * size, WHITE, 0.9 * (1 - t / 3));
        for (int i = 0; i < 8; i++) {
            double far = size * (i % 2 == 0 ? 1.3 : 0.7);
            brush.ray(0.4 + i * Math.PI / 4, far * 0.6 * Brush.out((t - 1) / 6), far * Brush.out(t / 2), 0.06 * size * left, i % 2 == 0 ? WHITE : effect.color(), left);
        }
    }

    /** What is left of somebody for a moment. */
    private static void vanish(Brush brush, Effect effect, float t, float left) {
        Random random = new Random(effect.entity() * 31L);
        for (int i = 0; i < 16; i++) {
            double x = (random.nextDouble() - 0.5) * 0.9;
            double low = effect.size() * random.nextDouble() * 0.6 + 0.12 * t;
            double high = low + effect.size() * (0.25 + 0.45 * random.nextDouble());
            double wide = 0.05 * left + 0.01;
            brush.to(x - wide, low, 0, 0).to(x + wide, low, 0, 0).to(x + wide, (low + high) / 2, 0, left).to(x - wide, (low + high) / 2, 0, left).fill(effect.color());
            brush.to(x - wide, (low + high) / 2, 0, left).to(x + wide, (low + high) / 2, 0, left).to(x + wide, high, 0, 0).to(x - wide, high, 0, 0).fill(effect.color());
        }
    }
}
