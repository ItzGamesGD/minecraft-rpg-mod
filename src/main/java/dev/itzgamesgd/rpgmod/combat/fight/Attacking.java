package dev.itzgamesgd.rpgmod.combat.fight;

import dev.itzgamesgd.rpgmod.combat.moves.CombatMoves;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** An {@link Attack} on its way: every tick the fighter turns, moves and strikes as it says (decision 0082). */
public final class Attacking {
    /** What a blow does to whoever it meets. */
    public interface Strikes {
        /** @return whether it hurt them */
        boolean strike(Blow blow, LivingEntity who);

        /** It ran into something hard. */
        default void crash() {
        }
    }

    /**
     * How a fighter's attacks look, and where they may take it.
     *
     * @param color  of what its weapon leaves in the air
     * @param thrown what it throws, and {@code size} how large that is drawn
     * @param ground whether it may go there
     * @param middle of the ground it fights on, and how far that reaches: where it may turn up all at once
     */
    public record Style(int color, ItemStack thrown, float size, Predicate<Vec3> ground, Optional<Vec3> middle, double around) {
        public Style(int color, ItemStack thrown, float size, Predicate<Vec3> ground) {
            this(color, thrown, size, ground, Optional.empty(), 0);
        }
    }

    private static final BlockParticleOption STONE = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AMETHYST_BLOCK.defaultBlockState());
    private static final int YELLOW = 0xFFC83C;
    private static final int RED = 0xFF3020;
    /** How far a cut leans to one side, in degrees. */
    private static final float SLANT = 32;
    /** Of the stone that grows in people. */
    public static final int VIOLET = 0xB070FF;
    /** It turns by this many degrees a tick at most while it raises its weapon. */
    private static final float TURN = 14;
    /** Whoever is this near to a body that runs past has slid out of its way. */
    private static final double BRUSHED = 1.6;

    private final Mob mob;
    private final Attack attack;
    private final Style style;
    private final Strikes strikes;
    /** From when on each blow is fixed. */
    private final int[] fixed;
    /** Nearer than this to its target it does not move: one still wants to see all of it, and the taller it is, the farther away. */
    private final double close;
    /** Whether it is itself what people are hit by, so that it does not stop in front of them. */
    private final boolean runs;
    private int into;
    private boolean stopped;
    private boolean crashed;
    /** Where its circle lies, and which way its line runs. */
    private Vec3 circle;
    private Vec3 along;
    /** The others that fall together with them, see {@link Blow#more}. */
    private List<Vec3> circles = List.of();
    private List<Vec3> lines = List.of();
    private Vec3 stride = Vec3.ZERO;
    private final Set<UUID> met = new HashSet<>();
    private final List<ThrownWeapon> thrown = new ArrayList<>();
    private List<? extends LivingEntity> all = List.of();

    public Attacking(Mob mob, Attack attack, Style style, LivingEntity target, Strikes strikes) {
        this.mob = mob;
        this.attack = attack;
        this.style = style;
        this.strikes = strikes;
        close = Math.max(1.7, 0.95 * mob.getBbHeight());
        circle = mob.position().add(ahead().scale(2));
        along = ahead();
        fixed = new int[attack.blows().size()];
        runs = attack.blows().stream().anyMatch(blow -> blow.shape() == Blow.Shape.BODY);
        int before = 0;
        for (int i = 0; i < fixed.length; i++) {
            fixed[i] = attack.blows().get(i).fixed(before);
            before = attack.blows().get(i).until();
        }
        warn(mob, attack.blows().getFirst().parryable());
        fix(target);
    }

    public Attack attack() {
        return attack;
    }

    /** How many ticks it has been going on. */
    public int into() {
        return into;
    }

    /** The blow that falls next, if there is one left. */
    public Optional<Blow> next() {
        return attack.blows().stream().filter(blow -> blow.until() > into).findFirst();
    }

    /** Where the next circle lies. */
    public Vec3 circle() {
        return circle;
    }

    /** Which way the next line runs, of length 1. */
    public Vec3 along() {
        return along;
    }

    /** Whether it would meet somebody there if it fell now. */
    public boolean threatens(Blow blow, Vec3 who) {
        if (blow.shape() == Blow.Shape.CIRCLE) return circles(blow).stream().anyMatch(at -> blow.meets(who.x - at.x, who.y - at.y, who.z - at.z, mob.getYRot(), along));
        Vec3 off = who.subtract(mob.position());
        if (!blow.shape().straight()) return blow.meets(off.x, off.y, off.z, mob.getYRot(), along);
        return lines(blow).stream().anyMatch(way -> runsOver(blow, off, way));
    }

    private boolean runsOver(Blow blow, Vec3 off, Vec3 along) {
        double on = off.x * along.x + off.z * along.z;
        return on > -1 && on < length(blow) + 1 && Math.abs(off.x * along.z - off.z * along.x) <= blow.width() / 2 + 0.3;
    }

    /** Nothing more comes of it. */
    public void stop() {
        stopped = true;
        thrown.forEach(ThrownWeapon::end);
    }

    /**
     * One tick of it.
     *
     * @param target whom it is for, if they are still there
     * @param all    whoever may be hit
     * @return false once it is over
     */
    public boolean tick(LivingEntity target, List<? extends LivingEntity> all) {
        if (stopped) return false;
        this.all = all;
        into++;
        turn(target);
        for (Step step : attack.steps()) go(step, target);
        List<Blow> blows = attack.blows();
        for (int i = 0; i < blows.size(); i++) {
            Blow blow = blows.get(i);
            if (into < blow.at() || into > blow.until()) continue;
            fall(blow);
            if (stopped) return false;
            if (into == blow.until() && i + 1 < blows.size()) warn(mob, blows.get(i + 1).parryable());
        }
        fix(target);
        return into < attack.length();
    }

    // ---- aiming

    private Vec3 ahead() {
        return Vec3.directionFromRotation(0, mob.getYRot());
    }

    /** It commits: from some tick on it no longer turns after the target. */
    private void turn(LivingEntity target) {
        for (int i = 0; i < fixed.length; i++) {
            Blow blow = attack.blows().get(i);
            if (blow.until() < into) continue;
            if (into < fixed[i]) {
                if (target != null) turnTo(target.position());
            } else if (blow.shape().straight()) turnTo(mob.position().add(along));
            else if (blow.shape() == Blow.Shape.CIRCLE && into < blow.at() - 6) turnTo(circle);
            return;
        }
    }

    private void turnTo(Vec3 there) {
        face(mob, there);
    }

    /** Turns it that way, as fast as someone with a raised weapon can. */
    public static void face(Mob mob, Vec3 there) {
        turn(mob, there, TURN);
    }

    private static void turn(Mob mob, Vec3 there, float most) {
        if (there.subtract(mob.position()).horizontalDistanceSqr() < 0.01) return;
        float yaw = (float) Math.toDegrees(Math.atan2(-(there.x - mob.getX()), there.z - mob.getZ()));
        mob.setYRot(Mth.approachDegrees(mob.getYRot(), yaw, most));
        mob.yBodyRot = mob.getYRot();
        mob.yHeadRot = mob.getYRot();
    }

    private void fix(LivingEntity target) {
        for (int i = 0; i < fixed.length; i++) if (fixed[i] == into) aim(attack.blows().get(i), target);
    }

    private void aim(Blow blow, LivingEntity target) {
        Vec3 at = mob.position();
        if (blow.shape() == Blow.Shape.CIRCLE) {
            at = circle = target == null ? at.add(ahead().scale(2)) : target.position();
            circles = beside(blow);
        }
        else if (blow.shape().straight()) {
            Vec3 way = target == null ? ahead() : target.position().subtract(at).multiply(1, 0, 1);
            along = way.lengthSqr() < 0.01 ? ahead() : way.normalize();
            lines = toBothSides(blow);
        } else if (blow.shape() == Blow.Shape.ARC) return;
        if (blow.parryable()) return;
        int stays = blow.shape().flies() ? ThrownWeapon.ticks(blow) : blow.until() - blow.at();
        for (Vec3 one : blow.shape() == Blow.Shape.CIRCLE ? circles(blow) : List.of(at)) {
            for (Vec3 way : blow.shape().straight() ? lines(blow) : List.of(along)) {
                new GroundMark(mob.getId(), blow.shape().straight(), one, yaw(way), (float) length(blow), (float) blow.width(), blow.at() - into, stays).show(level());
            }
        }
    }

    private static float yaw(Vec3 way) {
        return (float) Math.toDegrees(Math.atan2(-way.x, way.z));
    }

    /** Every circle of a blow, the one that was meant for the target first. */
    private List<Vec3> circles(Blow blow) {
        return blow.more() == 0 || circles.isEmpty() ? List.of(circle) : circles;
    }

    /** Every way it goes. */
    private List<Vec3> lines(Blow blow) {
        return blow.more() == 0 || lines.isEmpty() ? List.of(along) : lines;
    }

    /** The others stand in a ring around the first, turned at random, so that one never learns the gap between them by heart. */
    private List<Vec3> beside(Blow blow) {
        List<Vec3> all = new ArrayList<>(List.of(circle));
        double turned = mob.getRandom().nextDouble() * 2 * Math.PI;
        for (int i = 0; i < blow.more(); i++) {
            double angle = turned + 2 * Math.PI * i / blow.more();
            Vec3 there = circle.add(Math.cos(angle) * blow.apart(), 0, Math.sin(angle) * blow.apart());
            if (style.ground().test(there)) all.add(there);
        }
        return all;
    }

    private List<Vec3> toBothSides(Blow blow) {
        List<Vec3> all = new ArrayList<>(List.of(along));
        for (int i = 1; i <= blow.more() / 2; i++) {
            float off = (float) Math.toRadians(blow.apart() * i);
            all.add(along.yRot(off));
            all.add(along.yRot(-off));
        }
        return all;
    }

    /** How far a blow goes; a body as far as its steps take it. */
    private double length(Blow blow) {
        return blow.shape() == Blow.Shape.BODY ? attack.steps().stream().filter(step -> step.from() < blow.until()).mapToDouble(Step::blocks).sum() : blow.reach();
    }

    /** Its weapon flashes, in the color that says what helps against the next blow. */
    public static void warn(Mob mob, boolean parryable) {
        // In front of its chest, where whoever it faces is looking.
        Vec3 at = mob.position().add(0, mob.getBbHeight() * 0.75, 0).add(Vec3.directionFromRotation(0, mob.getYRot()).scale(0.5));
        Effect.of(Effect.Kind.GLINT, mob, at, parryable ? 0.8 : 1.1, parryable ? YELLOW : RED).show((ServerLevel) mob.level());
        // Heard from as far away as an axe may come flying.
        (parryable ? RpgSounds.WARNING_YELLOW : RpgSounds.WARNING_RED).play(mob, 1.5, 1);
    }

    // ---- moving

    private void go(Step step, LivingEntity target) {
        // Whoever cannot walk stays where it is.
        if (mob.getAttributeValue(Attributes.MOVEMENT_SPEED) <= 0 || into < step.from() || into > step.to()) return;
        if (step.way() == Step.Way.BEHIND) {
            if (into == step.from() && target != null) appear(behind(target, step.blocks()), target.position());
            return;
        }
        if (step.way() == Step.Way.AWAY) {
            if (into == step.from()) appear(away(target, step.blocks()), target == null ? circle : target.position());
            return;
        }
        int ticks = step.to() - step.from();
        int gone = into - step.from();
        if (gone == ticks || crashed) {
            mob.setDeltaMovement(0, Math.min(0, mob.getDeltaMovement().y), 0);
            return;
        }
        if (gone == 0) stride = stride(step, target).scale(1.0 / ticks);
        else if (step.way() == Step.Way.FOLLOW && target != null) {
            Vec3 way = target.position().subtract(mob.position()).multiply(1, 0, 1);
            stride = way.length() < close ? Vec3.ZERO : way.normalize().scale(step.blocks() / ticks);
        }
        Vec3 there = mob.position().add(stride.scale(1.5));
        boolean stays = !style.ground().test(there) || step.way() == Step.Way.AHEAD && !runs && target != null && near(target);
        double rise = step.height() == 0 ? mob.getDeltaMovement().y : 4 * step.height() * (1 - (2.0 * gone + 1) / ticks) / ticks;
        mob.setDeltaMovement(stays ? 0 : stride.x, rise, stays ? 0 : stride.z);
        if (step.way() == Step.Way.AHEAD && step.height() == 0 && gone > 1) run();
    }

    private boolean near(LivingEntity target) {
        return target.position().subtract(mob.position()).horizontalDistance() < close;
    }

    private Vec3 stride(Step step, LivingEntity target) {
        if (step.way() == Step.Way.AHEAD) return along.scale(step.blocks());
        Vec3 way = (target == null ? ahead() : target.position().subtract(mob.position())).multiply(1, 0, 1);
        double far = way.length();
        if (far < 0.1) return Vec3.ZERO;
        if (step.way() == Step.Way.BACK) return way.scale(-step.blocks() / far);
        return way.scale(Math.min(step.blocks(), Math.max(0, far - close)) / far);
    }

    /** Whoever runs people over runs into walls as well. A short lunge only stops there. */
    private void run() {
        BlockState ground = level().getBlockState(mob.getBlockPosBelowThatAffectsMyMovement());
        if (!ground.isAir()) level().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), mob.getX(), mob.getY() + 0.1, mob.getZ(), 5, 0.4, 0.05, 0.4, 0.1);
        if (!runs || !mob.horizontalCollision || mob.minorHorizontalCollision) return;
        crashed = true;
        RpgSounds.SMASH.play(mob, 1.5, 1);
        Effect.of(Effect.Kind.SLAM, mob, mob.position().add(along.scale(mob.getBbWidth())), 1.6, style.color()).show(level());
        strikes.crash();
    }

    /** Behind their back, or as near to it as there is room. */
    private Optional<Vec3> behind(LivingEntity target, double blocks) {
        for (int turn : new int[] {180, 150, 210, 120, 240, 90, 270}) {
            Vec3 there = target.position().add(Vec3.directionFromRotation(0, target.getYHeadRot() + turn).scale(blocks));
            for (int up = 1; up >= -2; up--) {
                BlockPos feet = BlockPos.containing(there).above(up);
                Vec3 at = new Vec3(there.x, feet.getY(), there.z);
                if (level().getBlockState(feet.below()).isFaceSturdy(level(), feet.below(), net.minecraft.core.Direction.UP) && style.ground().test(at)
                        && level().noCollision(mob, mob.getDimensions(mob.getPose()).makeBoundingBox(at))) return Optional.of(at);
            }
        }
        return Optional.empty();
    }

    /** Somewhere on its ground where nobody is near. */
    private Optional<Vec3> away(LivingEntity target, double blocks) {
        return style.middle().flatMap(middle -> elsewhere(mob, middle, style.around(), style.ground(), all, target, blocks));
    }

    /**
     * A spot on a round ground to turn up at: as far as asked from everybody, or else as far as there is.
     *
     * @param target who should be in sight from there, or null
     */
    public static Optional<Vec3> elsewhere(Mob mob, Vec3 middle, double around, Predicate<Vec3> ground, List<? extends LivingEntity> all, LivingEntity target, double blocks) {
        Vec3 best = null;
        double most = -1;
        double turned = mob.getRandom().nextDouble() * 2 * Math.PI;
        for (int i = 0; i < 24; i++) {
            double angle = turned + 2 * Math.PI * i / 12;
            double far = around * (i < 12 ? 0.75 : 0.4);
            Vec3 at = new Vec3(middle.x + Math.cos(angle) * far, middle.y, middle.z + Math.sin(angle) * far);
            BlockPos feet = BlockPos.containing(at);
            if (!mob.level().getBlockState(feet.below()).isFaceSturdy(mob.level(), feet.below(), net.minecraft.core.Direction.UP) || !ground.test(at)
                    || !mob.level().noCollision(mob, mob.getDimensions(mob.getPose()).makeBoundingBox(at))) continue;
            if (target != null && mob.level().clip(new ClipContext(at.add(0, mob.getEyeHeight(), 0), target.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob)).getType() != HitResult.Type.MISS) continue;
            double near = all.stream().mapToDouble(who -> who.position().subtract(at).horizontalDistance()).min().orElse(blocks);
            if (near >= blocks) return Optional.of(at);
            if (near <= most) continue;
            most = near;
            best = at;
        }
        // One that would stand nearer than it does now stays.
        double now = all.stream().mapToDouble(who -> who.distanceTo(mob)).min().orElse(0);
        return most > now ? Optional.of(best) : Optional.empty();
    }

    private void appear(Optional<Vec3> there, Vec3 facing) {
        there.ifPresent(at -> turnUp(mob, at, facing, style.color()));
    }

    /** It is gone, and stands there. */
    public static void turnUp(Mob mob, Vec3 there, Vec3 facing, int color) {
        ServerLevel level = (ServerLevel) mob.level();
        Effect.of(Effect.Kind.VANISH, mob, mob.position(), mob.getBbHeight(), color).show(level);
        mob.teleportTo(there.x, there.y, there.z);
        turn(mob, facing, 360);
        RpgSounds.VANISH.play(mob, 1, 1);
        Effect.of(Effect.Kind.VANISH, mob, mob.position(), mob.getBbHeight(), color).show(level);
    }

    // ---- striking

    private ServerLevel level() {
        return (ServerLevel) mob.level();
    }

    private void fall(Blow blow) {
        if (into == blow.at()) show(blow);
        if (blow.shape().flies()) {
            for (Vec3 way : lines(blow)) {
                ThrownWeapon one = new ThrownWeapon(level(), mob, style.thrown(), blow, way, style.size(), () -> all, strikes);
                thrown.add(one);
                level().addFreshEntity(one);
            }
            return;
        }
        // One that hurts nobody is only the moment at which something else happens.
        if (blow.damage() == 0) return;
        for (LivingEntity who : all) {
            Vec3 off = who.position().subtract(mob.position());
            if (blow.shape() == Blow.Shape.BODY) touch(blow, who, off);
            else if (meets(blow, who) && (blow.shape() != Blow.Shape.ARC || mob.getSensing().hasLineOfSight(who))) strikes.strike(blow, who);
            // Whoever slid out of it in time has dodged it as well.
            else CombatMoves.current().whiffed(mob, who, blow.shape() == Blow.Shape.CIRCLE ? mob.position().distanceTo(circle) + blow.reach() : blow.reach());
            // A parry may have brought it down.
            if (stopped) return;
        }
    }

    private boolean meets(Blow blow, LivingEntity who) {
        for (Vec3 from : blow.shape() == Blow.Shape.CIRCLE ? circles(blow) : List.of(mob.position())) {
            Vec3 off = who.position().subtract(from);
            for (Vec3 way : lines(blow)) if (blow.meets(off.x, off.y, off.z, mob.getYRot(), way)) return true;
        }
        return false;
    }

    /** Nobody is run over twice. */
    private void touch(Blow blow, LivingEntity who, Vec3 off) {
        if (met.contains(who.getUUID()) || crashed) return;
        if (blow.meets(off.x, off.y, off.z, mob.getYRot(), along)) {
            met.add(who.getUUID());
            strikes.strike(blow, who);
        } else if (off.horizontalDistance() < blow.width() / 2 + BRUSHED && CombatMoves.current().whiffed(mob, who, blow.width())) met.add(who.getUUID());
    }

    private void show(Blow blow) {
        ServerLevel level = level();
        switch (blow.shape()) {
            case ARC -> {
                RpgSounds.SWING_HEAVY.play(mob, 1, 1);
                // One cut comes from the right, the next from the left.
                float tilt = attack.strikes().indexOf(blow.at()) % 2 == 0 ? SLANT : -SLANT;
                new Effect(Effect.Kind.SLASH, mob.getId(), mob.getId(), mob.position().add(0, mob.getBbHeight() * 0.6, 0), mob.getYRot(), 0, tilt,
                        blade(blow), (float) blow.degrees(), style.color()).show(level);
            }
            case AROUND -> {
                if (blow.damage() == 0) return;
                if (blow.stone()) {
                    RpgSounds.SMASH.play(mob, 1.5, 0.9);
                    Effect.of(Effect.Kind.SLAM, mob, mob.position(), blow.reach(), VIOLET).show(level);
                    stones(level, mob.position(), blow.reach());
                    return;
                }
                RpgSounds.SWING_HEAVY.play(mob, 1.2, 0.85);
                new Effect(Effect.Kind.SLASH, mob.getId(), mob.getId(), mob.position().add(0, mob.getBbHeight() * 0.5, 0), mob.getYRot(), 0, 8, blade(blow), 360, style.color()).show(level);
            }
            case CIRCLE -> {
                RpgSounds.SMASH.play(level, circle, mob.getSoundSource(), 1.5, 1);
                for (Vec3 at : circles(blow)) {
                    Effect.of(Effect.Kind.SLAM, mob, at, blow.reach(), blow.stone() ? VIOLET : style.color()).show(level);
                    if (blow.stone()) stones(level, at, blow.reach());
                }
            }
            case LINE -> {
                if (blow.stone()) lines(blow).forEach(way -> spikes(blow, way));
                else {
                    RpgSounds.SWING_HEAVY.play(mob, 1, 1.2);
                    for (Vec3 way : lines(blow)) new Effect(Effect.Kind.THRUST, mob.getId(), mob.getId(), mob.position().add(0, mob.getBbHeight() * 0.55, 0), yaw(way), 0, 0, (float) blow.reach(), (float) blow.width(), style.color()).show(level);
                }
            }
            case BODY -> RpgSounds.HEAVY_STEP.play(mob, 1.5, 1);
            case THROWN, RETURNS -> {
                if (blow.stone()) RpgSounds.SPARK.play(mob, 1.2, 0.8);
                else RpgSounds.AXE_THROWN.play(mob, 1.5, 1);
            }
        }
    }

    /** How far from it a cut is seen: in front of whoever is nearest, or it would go by under their eyes. */
    private float blade(Blow blow) {
        double near = all.stream().mapToDouble(who -> who.position().subtract(mob.position()).horizontalDistance()).min().orElse(blow.reach());
        return (float) Math.max(0.5 * mob.getBbHeight(), Math.min(0.42 * blow.reach(), near - 1));
    }

    /** Violet stone shoots out of the ground all along the line. */
    private void spikes(Blow blow, Vec3 along) {
        for (double far = 1; far <= blow.reach(); far += 0.7) {
            double aside = (mob.getRandom().nextDouble() - 0.5) * (blow.width() - 1);
            stone(level(), mob.position().add(along.scale(far)).add(-along.z * aside, 0, along.x * aside), blow.width() / 5);
        }
        RpgSounds.STONE.play(mob, 2, 0.95);
    }

    /** The same all over a circle. */
    public static void stones(ServerLevel level, Vec3 middle, double radius) {
        for (double far = 0.4; far <= radius - 0.3; far += 0.75) {
            int many = Math.max(1, (int) (far * 5));
            for (int i = 0; i < many; i++) {
                double angle = 2 * Math.PI * (i + level.getRandom().nextDouble() * 0.6) / many;
                stone(level, middle.add(Math.cos(angle) * far, 0, Math.sin(angle) * far), 0.3);
            }
        }
        RpgSounds.STONE.play(level, middle, SoundSource.HOSTILE, 2, 1);
    }

    static void stone(ServerLevel level, Vec3 at, double wide) {
        level.sendParticles(STONE, at.x, at.y + 0.6, at.z, 5, wide, 0.5, wide, 0.12);
        level.sendParticles(ParticleTypes.WITCH, at.x, at.y + 0.3, at.z, 2, wide, 0.3, wide, 0);
        // Not right in front of somebody's eyes.
        if (level.getNearestPlayer(at.x, at.y, at.z, 1.2, false) == null) StoneSpike.grow(level, at);
    }
}
