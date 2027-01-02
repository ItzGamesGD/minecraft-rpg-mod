package dev.itzgamesgd.rpgmod.combat.skill;

import dev.itzgamesgd.rpgmod.combat.dummy.TrainingDummy;
import dev.itzgamesgd.rpgmod.combat.fight.Effect;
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
    private static final Identifier SLOW_FALL = RpgIds.id("rise");
    /** How high a wave flies, and up to how many degrees up or down it still goes along the ground. */
    private static final double OVER_GROUND = 1;
    private static final float LEVEL = 40;
    /** How far before an enemy a leap ends, and at whom it can be. */
    private static final double ARM = 1.3;
    private static final double HIGHER = 2;
    private static final SkillArea AIM = new SkillArea(32, 100);
    /** From how high up a sword falls. */
    private static final double SKY = 13;

    private final List<SkillPart> parts;
    /** Of the press, so a counter that was open then makes all of it stronger and one that opens later none of it. */
    private final double attack;
    private final Aftermath aftermath;
    /** Whom each part has struck. */
    private final Map<Integer, Set<UUID>> struck = new HashMap<>();
    /** How many each part has hit. */
    private final Map<Integer, Integer> hits = new HashMap<>();
    /** Whether all parts together are one blow, which hits nobody twice. */
    private final boolean single;
    /** The parts from this one on need somebody to be hit by the time they begin, and whether nobody was. */
    private final int needHit;
    private boolean missed;
    private final Map<Integer, Flight> flights = new HashMap<>();
    private int tick;
    /** Whom the leap was at, and which way it goes each tick. */
    private Optional<UUID> aimed = Optional.empty();
    private Vec3 leap = Vec3.ZERO;
    /** Where the sword from the sky will land. */
    private Vec3 landing = Vec3.ZERO;
    /** Up to where the trail of a dash is seen. */
    private Vec3 trailed;
    /** Where the player was a tick ago, while they dive. */
    private Vec3 dived;

    /** Where a wave is and where it goes: along the ground, or straight on. */
    private record Flight(Vec3 at, Vec3 way, boolean low) {
    }

    SkillCast(List<SkillPart> parts, double attack, Aftermath aftermath) {
        this(parts, parts.size(), attack, aftermath, false);
    }

    /** What the second press makes of it, as strong as the first was. */
    SkillCast then(List<SkillPart> again) {
        return new SkillCast(again, attack, aftermath);
    }

    /** How long it has been going on. */
    int ticks() {
        return tick;
    }

    private SkillCast(List<SkillPart> parts, int needHit, double attack, Aftermath aftermath, boolean single) {
        this.parts = List.copyOf(parts);
        this.needHit = needHit;
        this.attack = attack;
        this.aftermath = aftermath;
        this.single = single;
    }

    /** All of it is one blow with the sword, which has already hit these. {@code onceHit} only happens if it hits anybody. */
    static SkillCast blow(List<SkillPart> always, List<SkillPart> onceHit, double attack, Aftermath aftermath, Collection<UUID> hit) {
        SkillCast cast = new SkillCast(Stream.concat(always.stream(), onceHit.stream()).toList(), always.size(), attack, aftermath, true);
        hit.forEach(id -> cast.strikes(0, id));
        return cast;
    }

    /** Counts it as hit. False if it already was. */
    private boolean strikes(int part, UUID target) {
        return struck(part).add(target);
    }

    private Set<UUID> struck(int part) {
        return struck.computeIfAbsent(single ? 0 : part, one -> new HashSet<>());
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
                if (part instanceof SkillPart.Leap leap && since >= part.ticks() && since < part.ticks() + 2) {
                    if (leap.height() == 0) trail(player);
                    if (since == part.ticks()) push(player, new Vec3(0, -0.6, 0));
                }
                // Whoever was carried up or down by this has not fallen.
                if (part instanceof SkillPart.Dive && since >= part.ticks()) player.resetFallDistance();
                continue;
            }
            if (i >= needHit && since == 0) missed = struck.values().stream().allMatch(Set::isEmpty);
            if (i >= needHit && missed) continue;
            switch (part) {
                case SkillPart.Dash dash -> {
                    trail(player);
                    dash(player, dash);
                }
                case SkillPart.Leap one -> {
                    // Whoever jumps does not come through there.
                    if (one.height() == 0) trail(player);
                    leap(player, one, since);
                }
                case SkillPart.Drop drop -> drop(player, drop, since);
                case SkillPart.Field field -> aftermath.fields().lay(player, field, attack);
                case SkillPart.Pull pull -> pull(player, pull, since);
                case SkillPart.Rise rise -> {
                    // Back on the ground there is nothing more to come.
                    if (rise(player, rise, since)) return false;
                }
                case SkillPart.Dive dive -> {
                    if (dive(player, dive, since)) tick = Math.max(tick, dive.at() + dive.ticks() - 1);
                }
                case SkillPart.Charge charge -> aftermath.charges().charge(player, charge, attack);
                case SkillPart.Show show -> show(player, show);
                case SkillPart.Slam slam -> FightLooks.slam(player, player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(slam.ahead())), slam.reach(), slam.color());
                case SkillPart.Motion motion -> {
                    if (since == 0) SkillMotion.show(player, motion);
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
        Vec3 way = Vec3.directionFromRotation(0, player.getYRot() + (float) dash.turned()).scale(dash.distance() / dash.ticks());
        // Down a little, to stay on ground that falls away.
        push(player, new Vec3(way.x, -0.25, way.z));
    }

    private static void land(ServerPlayer player) {
        AttributeInstance step = player.getAttribute(Attributes.STEP_HEIGHT);
        if (step != null) step.removeModifier(STRIDE);
        push(player, new Vec3(0, -0.1, 0));
    }

    /** It is over, or something else takes its place. */
    void stop(ServerPlayer player) {
        AttributeInstance step = player.getAttribute(Attributes.STEP_HEIGHT);
        if (step != null) step.removeModifier(STRIDE);
        AttributeInstance gravity = player.getAttribute(Attributes.GRAVITY);
        if (gravity != null && gravity.hasModifier(SLOW_FALL)) {
            gravity.removeModifier(SLOW_FALL);
            player.resetFallDistance();
        }
    }

    /** True once they are down again. */
    private static boolean rise(ServerPlayer player, SkillPart.Rise rise, int since) {
        player.resetFallDistance();
        AttributeInstance gravity = player.getAttribute(Attributes.GRAVITY);
        if (since == 0 && gravity != null) {
            gravity.addOrUpdateTransientModifier(new AttributeModifier(SLOW_FALL, -rise.slow(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            Vec3 now = player.getDeltaMovement();
            // The air holds them back a little on their way up.
            push(player, new Vec3(now.x * 0.5, Math.sqrt(2 * gravity.getValue() * rise.height()) * 1.12, now.z * 0.5));
        }
        return since > 4 && player.onGround();
    }

    /** True once they have met something. */
    private boolean dive(ServerPlayer player, SkillPart.Dive dive, int since) {
        player.resetFallDistance();
        Vec3 look = player.getLookAngle();
        // Always down a little, or they would never land.
        Vec3 way = new Vec3(look.x, Math.min(look.y, -0.22), look.z).normalize();
        Vec3 here = player.position();
        boolean stands = dived != null && here.distanceTo(dived) < 0.15 * dive.speed();
        dived = here;
        boolean met = !around(player.level(), player.getBoundingBox().inflate(0.7, 0.4, 0.7).move(way.scale(0.5))).isEmpty();
        if (since > 0 && (player.onGround() || met) || since > 3 && stands) {
            push(player, new Vec3(0, -0.4, 0));
            return true;
        }
        if (since > 0) trail(player);
        push(player, way.scale(dive.speed()));
        return false;
    }

    /** Everyone in the area comes a step nearer to the spot. Whoever stands firm comes less far, and a boss not at all. */
    private void pull(ServerPlayer player, SkillPart.Pull pull, int since) {
        ServerLevel level = player.level();
        Vec3 from = player.position().add(0, OVER_GROUND, 0);
        Vec3 way = pull.aims() ? player.getLookAngle() : Vec3.directionFromRotation(0, player.getYRot());
        HitResult wall = clip(player, pull.aims() ? player.getEyePosition() : from, (pull.aims() ? player.getEyePosition() : from).add(way.scale(pull.ahead())));
        Vec3 spot = wall.getLocation().subtract(way.scale(wall.getType() == HitResult.Type.MISS ? 0 : 0.4));
        HitResult ground = clip(player, spot, spot.add(0, -8, 0));
        if (ground.getType() != HitResult.Type.MISS) spot = ground.getLocation();
        Vec3 middle = pull.aims() ? spot : player.position();
        if (since % 4 == 0) FightLooks.vortex(player, spot, pull.aims() ? pull.area().reach() * 0.6 : 2.2, pull.color(), pull.look());
        for (LivingEntity target : around(level, new AABB(middle, middle).inflate(pull.area().reach() + 1, 4, pull.area().reach() + 1))) {
            if (target instanceof TrainingDummy || !pull.area().holds(target.getX() - middle.x, target.getZ() - middle.z, player.getYRot(), target.getBbWidth() / 2)) continue;
            double firm = target.getAttribute(Attributes.KNOCKBACK_RESISTANCE) == null ? 0 : target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
            Vec3 to = new Vec3(spot.x - target.getX(), 0, spot.z - target.getZ());
            if (firm >= 1 || to.length() < 0.3) continue;
            // Never past it.
            Vec3 step = to.normalize().scale(Math.min(pull.speed(), to.length() * 0.5) * (1 - firm));
            target.setDeltaMovement(step.x, target.getDeltaMovement().y, step.z);
            target.needsSync = true;
        }
    }

    private void leap(ServerPlayer player, SkillPart.Leap leap, int since) {
        if (since == 0) {
            // Whoever is nearest to where the player looks.
            Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
            Optional<LivingEntity> target = around(player.level(), player.getBoundingBox().inflate(leap.distance() + ARM, 2.5, leap.distance() + ARM)).stream()
                    .filter(e -> AIM.holds(e.getX() - player.getX(), e.getZ() - player.getZ(), player.getYRot(), 0) && sees(player, e))
                    .min(Comparator.comparingDouble(e -> -look.dot(flat(player, e).normalize()) * 6 + flat(player, e).length()));
            aimed = target.map(LivingEntity::getUUID);
            Vec3 way = target.map(e -> {
                Vec3 to = flat(player, e);
                Vec3 beside = new Vec3(-to.z, 0, to.x).normalize().scale(leap.aside());
                return to.normalize().scale(Math.clamp(to.length() - e.getBbWidth() / 2 - ARM, 0, leap.distance())).add(beside);
            }).orElseGet(() -> look.scale(leap.distance() / 2));
            // Up to whoever stands higher.
            double up = target.map(e -> Math.clamp(e.getY() - player.getY(), 0, HIGHER)).orElse(0.0);
            this.leap = way.add(0, up, 0).scale(1.0 / leap.ticks());
        }
        push(player, this.leap.add(0, leap.height(since + 1) - leap.height(since), 0));
    }

    private static Vec3 flat(LivingEntity from, LivingEntity to) {
        return new Vec3(to.getX() - from.getX(), 0, to.getZ() - from.getZ());
    }

    private void drop(ServerPlayer player, SkillPart.Drop drop, int since) {
        ServerLevel level = player.level();
        if (since == 0) {
            Vec3 from = player.position().add(0, OVER_GROUND, 0);
            Vec3 way = Vec3.directionFromRotation(0, player.getYRot());
            HitResult wall = clip(player, from, from.add(way.scale(drop.ahead() + 0.5)));
            Vec3 over = from.add(way.scale(Math.max(0, wall.getLocation().distanceTo(from) - 0.5)));
            HitResult ground = clip(player, over, over.add(0, -OVER_GROUND - 3, 0));
            landing = ground.getType() == HitResult.Type.MISS ? over.add(0, -OVER_GROUND, 0) : ground.getLocation();
            // Under a roof it cannot come from the sky, but it still comes from above.
            double high = clip(player, over, over.add(0, SKY, 0)).getLocation().y - over.y;
            level.addFreshEntity(new SkySword(level, landing, player.getYRot(), Math.max(high, 4), drop.ticks(), drop.item(), drop.size()));
            FightLooks.falls(player, landing, drop.reach(), drop.color());
        }
        if (since < drop.ticks() - 1) return;
        FightLooks.slam(player, landing, drop.reach(), drop.color());
        DamageSource source = level.damageSources().playerAttack(player);
        float damage = (float) (attack * drop.damage());
        SkillArea area = new SkillArea(drop.reach(), 360);
        Vec3 middle = landing.add(0, OVER_GROUND, 0);
        for (LivingEntity target : around(level, new AABB(landing, landing).inflate(drop.reach(), 2.5, drop.reach()))) {
            double dx = target.getX() - landing.x;
            double dz = target.getZ() - landing.z;
            boolean open = target instanceof TrainingDummy || clip(player, middle, target.getBoundingBox().getCenter()).getType() == HitResult.Type.MISS;
            if (!area.holds(dx, dz, 0, target.getBbWidth() / 2) || !open) continue;
            if (hurt(level, target, source, damage) && drop.knockback() > 0) target.knockback(drop.knockback(), -dx, -dz, source, damage);
        }
    }

    private static List<LivingEntity> around(ServerLevel level, AABB box) {
        return level.getEntitiesOfClass(LivingEntity.class, box, e -> e instanceof Enemy && e.isAlive());
    }

    private static void push(ServerPlayer player, Vec3 speed) {
        player.connection.send(new ClientboundSetEntityMotionPacket(player.getId(), speed));
    }

    private void strike(ServerPlayer player, SkillPart.Strike strike, int part) {
        ServerLevel level = player.level();
        DamageSource source = level.damageSources().playerAttack(player);
        float damage = (float) (attack * strike.damage());
        List<LivingEntity> near = around(level, player.getBoundingBox().inflate(strike.area().reach(), 1.5, strike.area().reach()));
        near.sort(Comparator.comparing((LivingEntity e) -> !aimed.equals(Optional.of(e.getUUID()))).thenComparingDouble(player::distanceToSqr));
        for (LivingEntity target : near) {
            if (hits.getOrDefault(part, 0) >= strike.most()) return;
            double dx = target.getX() - player.getX();
            double dz = target.getZ() - player.getZ();
            if (!strike.area().holds(dx, dz, player.getYRot(), target.getBbWidth() / 2) || !sees(player, target)) continue;
            if (!strikes(part, target.getUUID())) continue;
            hits.merge(part, 1, Integer::sum);
            if (hurt(level, target, source, damage) && strike.knockback() > 0) target.knockback(strike.knockback(), -dx, -dz, source, damage);
            aftermath.mark(player, target, strike.marks(), attack, struck(part));
        }
    }

    private static void show(ServerPlayer player, SkillPart.Show show) {
        switch (show.kind()) {
            case THRUST -> FightLooks.thrust(player, Effect.Kind.THRUST, show.reach(), show.color(), show.look());
            case RUSH -> FightLooks.thrust(player, Effect.Kind.RUSH, show.reach(), show.color(), show.look());
            case PIERCE -> FightLooks.thrust(player, Effect.Kind.PIERCE, show.reach(), show.color(), show.look());
            case WHIRL -> FightLooks.around(player, Effect.Kind.WHIRL, show.reach(), show.count(), show.color(), show.look());
            case GROUND -> FightLooks.around(player, Effect.Kind.GROUND, show.reach(), show.count(), show.color(), show.look());
            case PILLARS -> FightLooks.around(player, Effect.Kind.PILLARS, show.reach(), show.count(), show.color(), show.look());
            case GALE -> FightLooks.around(player, Effect.Kind.GALE, show.reach(), show.count(), show.color(), show.look());
            case SPIKES -> FightLooks.ahead(player, Effect.Kind.SPIKES, show.reach(), show.count(), show.angle(), show.color(), show.look());
            case BREATH -> FightLooks.ahead(player, Effect.Kind.BREATH, show.reach(), show.count(), show.angle(), show.color(), show.look());
            case BOLTS -> {
                double turned = player.getRandom().nextDouble() * 360;
                Vec3 from = player.position().add(0, OVER_GROUND, 0);
                for (int i = 0; i < show.count(); i++) {
                    Vec3 way = Vec3.directionFromRotation(0, (float) (turned + 360.0 * i / show.count())).scale(show.reach() * (0.75 + 0.25 * player.getRandom().nextDouble()));
                    FightLooks.bolt(player, from, clip(player, from, from.add(way.x, -0.7 * OVER_GROUND, way.z)).getLocation());
                }
            }
        }
    }

    /** All of its ways, each by itself. */
    private void fly(ServerPlayer player, SkillPart.Wave wave, int part) {
        for (int way = 0; way < wave.ways(); way++) fly(player, wave, part, way);
    }

    private void fly(ServerPlayer player, SkillPart.Wave wave, int part, int number) {
        int one = part * 16 + number;
        ServerLevel level = player.level();
        if (tick == wave.at()) {
            boolean low = Math.abs(player.getXRot()) <= LEVEL;
            Vec3 way = low ? Vec3.directionFromRotation(0, player.getYRot()) : player.getLookAngle();
            flights.put(one, new Flight(player.position().add(0, OVER_GROUND, 0), way.yRot((float) -Math.toRadians(wave.turned(number))), low));
        }
        Flight flight = flights.get(one);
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
            aftermath.mark(player, target, wave.marks(), attack, struck(part));
        }
        Vec3 side = new Vec3(-flight.way().z, 0, flight.way().x).normalize();
        Vec3 tip = end;
        boolean drawn = FightLooks.wave(player, tip, step, wave.width(), wave.leaning(number), wave.color(), wave.look());
        if (!drawn) wave.particle().flatMap(SkillPart::simple).ifPresent(particle -> {
            // What it leaves behind, its middle ahead.
            for (double off = -1; off <= 1; off += 0.25) {
                Vec3 spark = tip.add(side.scale(off * half)).subtract(flight.way().scale(0.9 * off * off));
                level.sendParticles(particle, spark.x, spark.y, spark.z, 1, 0.03, 0.03, 0.03, 0);
            }
        });
        if (stopped) flights.remove(one);
        else flights.put(one, new Flight(end, flight.way(), flight.low()));
    }

    private static HitResult clip(ServerPlayer player, Vec3 from, Vec3 to) {
        return player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
    }

    /** A straw man stands inside the blocks he is made of, which would hide him. */
    static boolean sees(LivingEntity from, LivingEntity target) {
        return from instanceof TrainingDummy || target instanceof TrainingDummy || from.hasLineOfSight(target);
    }

    /** The blow before this one must not take it away. */
    static boolean hurt(ServerLevel level, LivingEntity target, DamageSource source, float damage) {
        if (target instanceof TrainingDummy && source.getEntity() instanceof ServerPlayer player) Skills.struckDummy(player);
        target.damageCooldownTime = 0;
        return target.hurtServer(level, source, damage);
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
