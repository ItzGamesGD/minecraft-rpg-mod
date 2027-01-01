package dev.itzgamesgd.rpgmod.client.growth;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.itzgamesgd.rpgmod.client.combat.fight.FightEffects;
import dev.itzgamesgd.rpgmod.client.combat.fight.SkillPoses;
import dev.itzgamesgd.rpgmod.client.gear.CoreEquipScreen;
import dev.itzgamesgd.rpgmod.client.gear.RuneEquipScreen;
import dev.itzgamesgd.rpgmod.combat.fight.Effect;
import dev.itzgamesgd.rpgmod.core.GrowthParticles;
import dev.itzgamesgd.rpgmod.core.vfx.GrowthEffect;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Receives {@link GrowthEffect} packets from the server and plays ~1-second world-space particle bursts
 * and 3D effect models ({@code breakthrough_ring}, {@code level_up}) visible to all nearby players.
 */
public final class GrowthWorldEffects {
    private record Active(GrowthEffect effect, float startedTick, int durationTicks) {
    }

    private static final List<Active> ACTIVE = new ArrayList<>();
    private static final GrowthModels MODELS = new GrowthModels();
    private static ClientLevel currentLevel;
    /** A rune goes into the weapon: at this tick the blade has taken it in, and then it is over. */
    private static final int TAKEN = 20;
    private static final int ENDS = 36;

    private static int ticks;

    private GrowthWorldEffects() {
    }

    public static void install() {
        ClientPlayNetworking.registerGlobalReceiver(GrowthEffect.TYPE, (effect, context) -> begin(effect));
        ClientTickEvents.END_LEVEL_TICK.register(level -> {
            syncLevel(level);
            if (!level.tickRateManager().runsNormally()) return;
            ticks++;
            tickActive(level);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> syncLevel(null));
        LevelRenderEvents.COLLECT_SUBMITS.register(GrowthWorldEffects::render);
    }

    private static void syncLevel(ClientLevel level) {
        if (level == currentLevel) return;
        currentLevel = level;
        ACTIVE.clear();
    }

    private static float now() {
        return ticks + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    private static int durationOf(GrowthEffect.Kind kind) {
        return switch (kind) {
            case ENHANCE -> 20;        // 1.0 s
            case BREAKTHROUGH -> 24;   // 1.2 s
            case RUNE_EQUIP -> ENDS;
            case RUNE_UNEQUIP -> 16;   // 0.8 s
            case RUNE_COMBINE -> 20;   // 1.0 s
            case LEVEL_UP -> 24;       // 1.2 s
        };
    }

    /** What goes into a weapon, and not into armor as a core does. */
    private static boolean rune(GrowthEffect effect) {
        return effect.kind() == GrowthEffect.Kind.RUNE_EQUIP && !effect.variant().equals("core");
    }

    /** The middle of a blade that is held upright before the face. */
    private static Vec3 blade(ClientLevel level, GrowthEffect effect) {
        Vec3 at = anchor(level, effect, 1).add(0, 1.45, 0);
        Entity owner = level.getEntity(effect.entityId());
        // Right before one's own eyes every spark would be as large as a hand.
        boolean own = owner == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        if (!own) return owner == null ? at : at.add(Vec3.directionFromRotation(0, owner.getYRot()).scale(0.75));
        // Where the blade is in the picture: to the right of its middle, and higher.
        Vec3 ahead = owner.getLookAngle();
        Vec3 right = Vec3.directionFromRotation(0, owner.getYRot() + 90);
        return owner.getEyePosition().add(ahead.scale(1.9)).add(right.scale(0.45)).add(right.cross(ahead).scale(0.46));
    }

    /** The light of the rune is drawn in from all sides, faster and faster, and at last the blade takes it in. */
    private static void infuse(ClientLevel level, GrowthEffect effect, int age) {
        SimpleParticleType particle = GrowthParticles.forRuneElement(effect.variant());
        Vec3 blade = blade(level, effect);
        if (age < TAKEN) {
            double far = 1.1 * (1 - 0.6 * age / TAKEN);
            for (int i = 0; i < 3; i++) {
                double angle = age * 0.55 + i * Mth.TWO_PI / 3;
                double high = -0.55 + 1.1 * ((age * 0.13 + i / 3.0) % 1);
                if (particle == GrowthParticles.RUNE_INFUSE) GrowthParticle.tintNext(effect.color());
                level.addParticle(particle, blade.x + Math.cos(angle) * far, blade.y + high, blade.z + Math.sin(angle) * far,
                        -Math.cos(angle) * far * 0.09 - Math.sin(angle) * 0.06, -high * 0.05, -Math.sin(angle) * far * 0.09 + Math.cos(angle) * 0.06);
            }
            return;
        }
        if (age != TAKEN) return;
        for (int i = 0; i < 26; i++) {
            double angle = Mth.TWO_PI * i / 26;
            double speed = 0.05 + 0.06 * level.getRandom().nextDouble();
            if (particle == GrowthParticles.RUNE_INFUSE) GrowthParticle.tintNext(effect.color());
            level.addParticle(particle, blade.x, blade.y + (i % 5 - 2) * 0.16, blade.z, Math.cos(angle) * speed, 0.03 + 0.05 * (i % 3), Math.sin(angle) * speed);
        }
        float yaw = level.getEntity(effect.entityId()) instanceof Entity owner ? owner.getYRot() : 0;
        FightEffects.show(new Effect(Effect.Kind.HIT, -1, -1, blade, yaw, 0, 0, 1.5F, 0, effect.color(), "burst_" + effect.variant()));
    }

    private static void begin(GrowthEffect effect) {
        ClientLevel level = Minecraft.getInstance().level;
        syncLevel(level);
        if (level == null) return;
        ACTIVE.add(new Active(effect, now(), durationOf(effect.kind())));
        Minecraft minecraft = Minecraft.getInstance();
        boolean own = minecraft.player != null && minecraft.player.getId() == effect.entityId();
        // Nothing of it could be seen behind the window.
        if (effect.kind() == GrowthEffect.Kind.RUNE_EQUIP && own && (minecraft.gui.screen() instanceof RuneEquipScreen || minecraft.gui.screen() instanceof CoreEquipScreen)) minecraft.gui.setScreen(null);
        if (rune(effect)) SkillPoses.kindle(effect.entityId(), TAKEN, ENDS);
        else spawnInitialBurst(level, effect);
    }

    private static Vec3 anchor(ClientLevel level, GrowthEffect effect, float partialTick) {
        Entity owner = level.getEntity(effect.entityId());
        return owner == null ? effect.at() : owner.getPosition(partialTick);
    }

    private static void spawnInitialBurst(ClientLevel level, GrowthEffect effect) {
        Vec3 pos = anchor(level, effect, 1.0F);
        switch (effect.kind()) {
            case ENHANCE -> {
                for (int i = 0; i < 16; i++) {
                    double angle = (Mth.TWO_PI * i) / 16.0;
                    double speed = 0.08 + level.getRandom().nextDouble() * 0.1;
                    level.addParticle(GrowthParticles.ENHANCE_SPARK,
                            pos.x + Math.cos(angle) * 0.35, pos.y + 1.05 + (level.getRandom().nextDouble() - 0.5) * 0.3, pos.z + Math.sin(angle) * 0.35,
                            Math.cos(angle) * speed, 0.06 + level.getRandom().nextDouble() * 0.08, Math.sin(angle) * speed);
                }
            }
            case BREAKTHROUGH -> {
                for (int i = 0; i < 20; i++) {
                    double angle = (Mth.TWO_PI * i) / 20.0;
                    level.addParticle(GrowthParticles.BREAKTHROUGH_RING,
                            pos.x + Math.cos(angle) * 0.85, pos.y + 0.4 + (i % 3) * 0.35, pos.z + Math.sin(angle) * 0.85,
                            Math.cos(angle) * 0.09, 0.08, Math.sin(angle) * 0.09);
                }
                for (int i = 0; i < 12; i++) {
                    double angle = (Mth.TWO_PI * i) / 12.0;
                    level.addParticle(GrowthParticles.ENHANCE_SPARK,
                            pos.x + Math.cos(angle) * 0.4, pos.y + 1.1, pos.z + Math.sin(angle) * 0.4,
                            Math.cos(angle) * 0.12, 0.11, Math.sin(angle) * 0.12);
                }
            }
            case RUNE_EQUIP, RUNE_COMBINE -> {
                SimpleParticleType particle = GrowthParticles.forRuneElement(effect.variant());
                boolean tinted = particle == GrowthParticles.RUNE_INFUSE;
                int count = effect.kind() == GrowthEffect.Kind.RUNE_COMBINE ? 20 : 16;
                for (int i = 0; i < count; i++) {
                    double angle = (Mth.TWO_PI * i) / count;
                    double r = 0.55 + (i % 2) * 0.25;
                    if (tinted) GrowthParticle.tintNext(effect.color());
                    level.addParticle(particle,
                            pos.x + Math.cos(angle) * r, pos.y + 0.7 + (i % 4) * 0.22, pos.z + Math.sin(angle) * r,
                            -Math.sin(angle) * 0.07, 0.07 + level.getRandom().nextDouble() * 0.05, Math.cos(angle) * 0.07);
                }
            }
            case RUNE_UNEQUIP -> {
                SimpleParticleType particle = GrowthParticles.forRuneElement(effect.variant());
                boolean tinted = particle == GrowthParticles.RUNE_INFUSE;
                for (int i = 0; i < 10; i++) {
                    double angle = (Mth.TWO_PI * i) / 10.0;
                    if (tinted) GrowthParticle.tintNext(effect.color());
                    level.addParticle(particle,
                            pos.x + Math.cos(angle) * 0.4, pos.y + 1.0, pos.z + Math.sin(angle) * 0.4,
                            Math.cos(angle) * 0.09, 0.02, Math.sin(angle) * 0.09);
                }
            }
            case LEVEL_UP -> {
                for (int i = 0; i < 22; i++) {
                    double angle = (Mth.TWO_PI * i) / 22.0;
                    double r = 0.65 + (i % 3) * 0.2;
                    level.addParticle(GrowthParticles.LEVEL_UP,
                            pos.x + Math.cos(angle) * r, pos.y + 0.25 + (i % 5) * 0.25, pos.z + Math.sin(angle) * r,
                            -Math.sin(angle) * 0.05, 0.1 + level.getRandom().nextDouble() * 0.06, Math.cos(angle) * 0.05);
                }
            }
        }
    }

    private static void tickActive(ClientLevel level) {
        ACTIVE.removeIf(active -> ticks - active.startedTick() > active.durationTicks());
        for (Active active : ACTIVE) {
            int age = (int) (ticks - active.startedTick());
            if (rune(active.effect())) {
                infuse(level, active.effect(), age);
                continue;
            }
            if (age < 1 || age > 12 || age % 2 != 0) continue;
            Vec3 pos = anchor(level, active.effect(), 1.0F);
            double swirl = age * 0.65;
            switch (active.effect().kind()) {
                case BREAKTHROUGH -> {
                    for (int k = 0; k < 2; k++) {
                        double a = swirl + k * Math.PI;
                        level.addParticle(GrowthParticles.BREAKTHROUGH_RING,
                                pos.x + Math.cos(a) * 0.9, pos.y + 0.3 + age * 0.12, pos.z + Math.sin(a) * 0.9,
                                0, 0.06, 0);
                    }
                }
                case LEVEL_UP -> {
                    for (int k = 0; k < 2; k++) {
                        double a = swirl + k * Math.PI;
                        level.addParticle(GrowthParticles.LEVEL_UP,
                                pos.x + Math.cos(a) * 0.75, pos.y + 0.2 + age * 0.14, pos.z + Math.sin(a) * 0.75,
                                0, 0.08, 0);
                    }
                }
                case RUNE_EQUIP, RUNE_COMBINE -> {
                    SimpleParticleType particle = GrowthParticles.forRuneElement(active.effect().variant());
                    boolean tinted = particle == GrowthParticles.RUNE_INFUSE;
                    if (tinted) GrowthParticle.tintNext(active.effect().color());
                    level.addParticle(particle,
                            pos.x + Math.cos(swirl) * 0.6, pos.y + 0.6 + age * 0.09, pos.z + Math.sin(swirl) * 0.6,
                            0, 0.05, 0);
                }
                default -> {
                }
            }
        }
    }

    private static void render(LevelRenderContext context) {
        if (currentLevel == null || currentLevel != Minecraft.getInstance().level || ACTIVE.isEmpty()) return;
        float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float time = now();
        Vec3 camera = context.levelState().cameraRenderState.pos;
        PoseStack pose = context.poseStack();
        for (Active active : List.copyOf(ACTIVE)) {
            GrowthEffect.Kind kind = active.effect().kind();
            if (kind != GrowthEffect.Kind.BREAKTHROUGH && kind != GrowthEffect.Kind.LEVEL_UP) continue;
            float progress = (time - active.startedTick()) / active.durationTicks();
            if (progress < 0.0F || progress >= 1.0F) continue;
            Vec3 pos = anchor(currentLevel, active.effect(), partialTick).subtract(camera);
            pose.pushPose();
            pose.translate(pos.x, pos.y + 0.15, pos.z);
            if (kind == GrowthEffect.Kind.BREAKTHROUGH) {
                MODELS.renderBreakthrough(pose, context.submitNodeCollector(), progress);
            } else {
                MODELS.renderLevelUp(pose, context.submitNodeCollector(), progress);
            }
            pose.popPose();
        }
    }
}
