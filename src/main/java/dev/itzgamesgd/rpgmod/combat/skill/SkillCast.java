package dev.itzgamesgd.rpgmod.combat.skill;

import dev.itzgamesgd.rpgmod.combat.dummy.TrainingDummy;
import dev.itzgamesgd.rpgmod.combat.fight.FightLooks;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A skill, or a technique of the sword, on its way: every tick it does what its parts say for that tick. */
final class SkillCast {
    private static final Identifier STRIDE = RpgIds.id("dash");
    /** How high a wave flies, and up to how many degrees up or down it still goes along the ground. */
    private static final double OVER_GROUND = 1;
    private static final float LEVEL = 40;

    private final List<SkillPart> parts;
    /** Of the press, so a counter that was open then makes all of it stronger and one that opens later none of it. */
    private final double attack;
    private final Burns burns;
    private final Set<String> struck = new HashSet<>();
    /** Whether all parts together are one blow, which hits nobody twice. */
    private final boolean single;
    /** The parts from this one on need somebody to be hit by the time they begin, and whether nobody was. */
    private final int needHit;
    private boolean missed;
    private final Map<Integer, Flight> flights = new HashMap<>();
    private int tick;
    /** Up to where the trail of a dash is seen. */
    private Vec3 trailed;

    /** Where a wave is and where it goes: along the ground, or straight on. */
    private record Flight(Vec3 at, Vec3 way, boolean low) {
    }

    SkillCast(Skill skill, double attack, Burns burns) {
        this(skill.parts(), skill.parts().size(), attack, burns, false);
    }

    private SkillCast(List<SkillPart> parts, int needHit, double attack, Burns burns, boolean single) {
        this.parts = List.copyOf(parts);
        this.needHit = needHit;
        this.attack = attack;
        this.burns = burns;
        this.single = single;
    }

    /** All of it is one blow with the sword, which has already hit these. {@code onceHit} only happens if it hits anybody. */
    static SkillCast blow(List<SkillPart> always, List<SkillPart> onceHit, double attack, Burns burns, Collection<UUID> hit) {
        SkillCast cast = new SkillCast(Stream.concat(always.stream(), onceHit.stream()).toList(), always.size(), attack, burns, true);
        hit.forEach(id -> cast.strikes(0, id));
        return cast;
    }

    /** Counts it as hit. False if it already was. */
    private boolean strikes(int part, UUID target) {
        return struck.add(key(part, target));
    }

    private String key(int part, UUID target) {
        return (single ? "" : part + "/") + target;
    }

    /** False once it is over. */
    boolean run(ServerPlayer player) {
        for (int i = 0; i < parts.size(); i++) {
            SkillPart part = parts.get(i);
            int since = tick - part.at();
            if (since < 0 || since >= part.ticks()) {
                if (part instanceof SkillPart.Dash && since >= part.ticks() && since < part.ticks() + 2) {
                    trail(player);
                    if (since == part.ticks()) land(player);
                }
                continue;
            }
            if (i >= needHit && since == 0) missed = struck.isEmpty();
            if (i >= needHit && missed) continue;
            switch (part) {
                case SkillPart.Dash dash -> {
                    trail(player);
                    dash(player, dash);
                }
                case SkillPart.Strike strike -> strike(player, strike, i);
                case SkillPart.Wave wave -> fly(player, wave, i);
                case SkillPart.Look look -> look(player, look);
                case SkillPart.Cut cut -> {
                    if (cut.wide()) FightLooks.wide(player, cut.area().reach(), cut.area().angle(), cut.tilt(), cut.color());
                    else FightLooks.cut(player, cut.area().angle() >= 360 ? 0.75 : 0.5, cut.area().reach(), cut.area().angle(), cut.tilt(), 0, cut.color(), cut.look());
                }
                // Never quite the same twice.
                case SkillPart.Sound sound -> sound.event().ifPresent(event -> player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        event, SoundSource.PLAYERS, (float) sound.volume(), (float) sound.pitch() * (0.97F + 0.06F * player.getRandom().nextFloat())));
            }
        }
        return ++tick <= Skill.ticks(parts);
    }

    private void trail(ServerPlayer player) {
        Vec3 before = trailed;
        trailed = player.position();
        if (before != null) FightLooks.trail(player, before);
    }

    /** The player's own client moves them, so walls stop them as when walking; for as long as it lasts a step can be a block high. */
    private static void dash(ServerPlayer player, SkillPart.Dash dash) {
        AttributeInstance step = player.getAttribute(Attributes.STEP_HEIGHT);
        if (step != null) step.addOrUpdateTransientModifier(new AttributeModifier(STRIDE, 0.5, AttributeModifier.Operation.ADD_VALUE));
        Vec3 way = Vec3.directionFromRotation(0, player.getYRot()).scale(dash.distance() / dash.ticks());
        // Down a little, to stay on ground that falls away.
        push(player, new Vec3(way.x, -0.25, way.z));
    }

    private static void land(ServerPlayer player) {
        AttributeInstance step = player.getAttribute(Attributes.STEP_HEIGHT);
        if (step != null) step.removeModifier(STRIDE);
        push(player, new Vec3(0, -0.1, 0));
    }

    private static void push(ServerPlayer player, Vec3 speed) {
        player.connection.send(new ClientboundSetEntityMotionPacket(player.getId(), speed));
    }

    private void strike(ServerPlayer player, SkillPart.Strike strike, int part) {
        ServerLevel level = player.level();
        DamageSource source = level.damageSources().playerAttack(player);
        float damage = (float) (attack * strike.damage());
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(strike.area().reach(), 1.5, strike.area().reach()),
                e -> e instanceof Enemy && e.isAlive())) {
            double dx = target.getX() - player.getX();
            double dz = target.getZ() - player.getZ();
            if (!strike.area().holds(dx, dz, player.getYRot(), target.getBbWidth() / 2) || !sees(player, target)) continue;
            if (!strikes(part, target.getUUID())) continue;
            if (hurt(level, target, source, damage) && strike.knockback() > 0) target.knockback(strike.knockback(), -dx, -dz, source, damage);
            for (SkillMark mark : strike.marks()) {
                switch (mark) {
                    case SkillMark.Burn burn -> burns.light(player, target, attack * burn.damage(), burn.seconds());
                    case SkillMark.Chain chain -> chain(level, target, source, chain, part);
                }
            }
        }
    }

    private void fly(ServerPlayer player, SkillPart.Wave wave, int part) {
        ServerLevel level = player.level();
        if (tick == wave.at()) {
            boolean low = Math.abs(player.getXRot()) <= LEVEL;
            flights.put(part, new Flight(player.position().add(0, OVER_GROUND, 0), low ? Vec3.directionFromRotation(0, player.getYRot()) : player.getLookAngle(), low));
        }
        Flight flight = flights.get(part);
        if (flight == null) return;
        Vec3 from = flight.at();
        Vec3 step = flight.way().scale(wave.distance() / wave.ticks());
        HitResult wall = clip(player, from, from.add(step));
        // Up a step in the ground, as someone who walks there would go.
        if (flight.low() && wall.getType() != HitResult.Type.MISS && clip(player, from, from.add(0, 1, 0)).getType() == HitResult.Type.MISS) {
            HitResult over = clip(player, from.add(0, 1, 0), from.add(step).add(0, 1, 0));
            if (over.getType() == HitResult.Type.MISS) {
                from = from.add(0, 1, 0);
                wall = over;
            }
        }
        boolean stopped = wall.getType() != HitResult.Type.MISS;
        Vec3 end = stopped ? wall.getLocation() : from.add(step);
        if (flight.low() && !stopped) {
            HitResult ground = clip(player, end, end.add(0, -OVER_GROUND - 1, 0));
            end = new Vec3(end.x, (ground.getType() == HitResult.Type.MISS ? end.y - OVER_GROUND - 1 : ground.getLocation().y) + OVER_GROUND, end.z);
        }
        double half = wave.width() / 2;
        DamageSource source = level.damageSources().playerAttack(player);
        float damage = (float) (attack * wave.damage());
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(half, 1, half), e -> e instanceof Enemy && e.isAlive())) {
            AABB reached = target.getBoundingBox().inflate(half, 0.4, half);
            if (!reached.contains(from) && !reached.contains(end) && reached.clip(from, end).isEmpty() || !strikes(part, target.getUUID())) continue;
            if (hurt(level, target, source, damage) && wave.knockback() > 0) target.knockback(wave.knockback(), -flight.way().x, -flight.way().z, source, damage);
        }
        Vec3 side = new Vec3(-flight.way().z, 0, flight.way().x).normalize();
        Vec3 tip = end;
        SkillPart.simple(wave.particle()).ifPresent(particle -> {
            // What it leaves behind, its middle ahead.
            for (double off = -1; off <= 1; off += 0.25) {
                Vec3 spark = tip.add(side.scale(off * half)).subtract(flight.way().scale(0.9 * off * off));
                level.sendParticles(particle, spark.x, spark.y, spark.z, 1, 0.03, 0.03, 0.03, 0);
            }
        });
        FightLooks.wave(player, tip, step, wave.width(), wave.color());
        if (stopped) flights.remove(part);
        else flights.put(part, new Flight(end, flight.way(), flight.low()));
    }

    private static HitResult clip(ServerPlayer player, Vec3 from, Vec3 to) {
        return player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
    }

    /** A straw man stands inside the blocks he is made of, which would hide him. */
    private static boolean sees(LivingEntity from, LivingEntity target) {
        return from instanceof TrainingDummy || target instanceof TrainingDummy || from.hasLineOfSight(target);
    }

    /** The blow before this one must not take it away. */
    private static boolean hurt(ServerLevel level, LivingEntity target, DamageSource source, float damage) {
        target.damageCooldownTime = 0;
        return target.hurtServer(level, source, damage);
    }

    /** Everyone it reaches counts as hit, so nobody is hit twice by the same blow. */
    private void chain(ServerLevel level, LivingEntity from, DamageSource source, SkillMark.Chain chain, int part) {
        for (int jump = 0; jump < chain.jumps(); jump++) {
            LivingEntity last = from;
            Optional<LivingEntity> next = level.getEntitiesOfClass(LivingEntity.class, last.getBoundingBox().inflate(chain.reach()),
                    e -> e instanceof Enemy && e.isAlive() && !struck.contains(key(part, e.getUUID())) && e.distanceTo(last) <= chain.reach() && sees(last, e))
                    .stream().min(Comparator.comparingDouble(last::distanceToSqr));
            if (next.isEmpty()) return;
            LivingEntity target = next.get();
            strikes(part, target.getUUID());
            Vec3 start = last.getBoundingBox().getCenter();
            Vec3 way = target.getBoundingBox().getCenter().subtract(start);
            for (double at = 0; at < way.length(); at += 0.25) {
                Vec3 spark = start.add(way.scale(at / way.length()));
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, spark.x, spark.y, spark.z, 1, 0.05, 0.05, 0.05, 0);
            }
            hurt(level, target, source, (float) (attack * chain.damage()));
            from = target;
        }
    }

    private static void look(ServerPlayer player, SkillPart.Look look) {
        look.options().ifPresent(particle -> {
            for (int n = 0; n < look.count(); n++) {
                Vec3 way = Vec3.directionFromRotation(0, (float) look.area().way(player.getYRot(), n, look.count())).scale(look.area().reach());
                player.level().sendParticles(particle, player.getX() + way.x, player.getY() + look.height(), player.getZ() + way.z, 1, 0, 0, 0, 0);
            }
        });
    }
}
