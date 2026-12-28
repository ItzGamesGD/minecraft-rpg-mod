package dev.itzgamesgd.rpgmod.npc;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Has a figure do one {@link Act} after the other (decision 0081). */
final class Actor {
    /** How close someone has to come to be looked at. */
    private static final double LOOK = 7;
    private static final float TURNS = 18;
    private static final int HOP_TICKS = 8;
    private static final double HOP = 0.45;

    private final Mannequin figure;
    private final Frame frame;
    /** Sits on something, and only turns the head until they get up. */
    private boolean seated;
    private final Walker walker = new Walker();
    private List<Act> acts = List.of();
    private boolean again;
    private int next;
    /** Of the act they are at. */
    private boolean begun;
    private int ticks;
    private float facing;
    private Act.Pose pose;
    private double floor;
    private int heldUntil = Integer.MIN_VALUE;
    private Optional<Vec3> turned = Optional.empty();
    private boolean gone;
    private boolean vanished;

    Actor(Mannequin figure, Frame frame, boolean seated, Act.Pose pose) {
        this.figure = figure;
        this.frame = frame;
        this.seated = seated;
        facing = figure.getYRot();
        floor = figure.getY();
        take(pose);
    }

    Mannequin figure() {
        return figure;
    }

    /** What they do from now on. @param again over and over */
    void play(List<Act> acts, boolean again) {
        this.acts = acts;
        this.again = again;
        next = 0;
        begun = false;
        walker.stop();
        land();
    }

    boolean idle() {
        return next >= acts.size();
    }

    /** Has said that they are not to be seen any more. */
    boolean gone() {
        return gone;
    }

    /** And that nobody has to look away first. */
    boolean vanished() {
        return vanished;
    }

    /** They speak to someone: until then they stand still, turned to a spot if there is one. */
    void hold(int until, Optional<Vec3> toward) {
        heldUntil = until;
        turned = toward;
        land();
    }

    /** @param watcher the only one who sees them, or empty if everyone does */
    void tick(int now, Optional<ServerPlayer> watcher) {
        if (now < heldUntil) {
            turned.ifPresentOrElse(there -> face(Figures.toward(figure, there.x, there.z)), () -> watch(watcher));
            return;
        }
        if (idle()) {
            watch(watcher);
            return;
        }
        Act act = acts.get(next);
        if (!begun) {
            begun = true;
            ticks = 0;
            begin(act, watcher);
        }
        if (goesOn(act, watcher)) {
            ticks++;
            return;
        }
        begun = false;
        next++;
        if (idle() && again) next = 0;
    }

    private void begin(Act act, Optional<ServerPlayer> watcher) {
        switch (act) {
            case Act.Go go -> {
                rise();
                figure.setPose(Pose.STANDING);
                walker.go(figure, frame.at(go.to()));
            }
            case Act.Take take -> {
                if (take.pose() == Act.Pose.STANDS) rise();
                take(take.pose());
            }
            case Act.Feel feel -> feel(feel.mood(), watcher);
            case Act.Rustle rustle -> rustle(frame.at(rustle.at()), watcher);
            case Act.Gone goes -> {
                gone = true;
                vanished = goes.leaves();
                if (vanished) swirl(watcher);
            }
            case Act.Hop ignored -> floor = figure.getY();
            default -> { }
        }
    }

    /** One tick of it. False once it is done. */
    private boolean goesOn(Act act, Optional<ServerPlayer> watcher) {
        switch (act) {
            case Act.Go go -> {
                if (walker.walk(figure, go.speed())) return true;
                facing = figure.getYRot();
                take(pose);
                return false;
            }
            case Act.Wait wait -> {
                watch(watcher);
                return ticks + 1 < wait.ticks();
            }
            case Act.Look look -> {
                Vec3 there = look.at().map(frame::at).or(() -> Optional.ofNullable(watcher.<Player>map(player -> player).orElseGet(() -> figure.level().getNearestPlayer(figure, 32)))
                        .map(Player::position)).orElse(null);
                if (there == null) return false;
                return face(Figures.toward(figure, there.x, there.z)) && ticks < 40;
            }
            case Act.Swing swing -> {
                if (ticks % swing.every() == 0) {
                    figure.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
                    swing.breaks().ifPresent(block -> bits(Prop.state(block), watcher));
                }
                return ticks + 1 < swing.times() * swing.every();
            }
            case Act.Hop hop -> {
                double t = (ticks % HOP_TICKS + 1) / (double) HOP_TICKS;
                raise(4 * HOP * t * (1 - t));
                return ticks + 1 < hop.times() * HOP_TICKS;
            }
            default -> {
                return false;
            }
        }
    }

    private void rise() {
        if (!seated) return;
        seated = false;
        figure.stopRiding();
        figure.snapTo(figure.getX(), frame.height(figure.getX(), figure.getZ()), figure.getZ(), facing, 0);
    }

    /** Whoever lies has their head where they would look standing. The game draws them turned the other way round. */
    private void take(Act.Pose taken) {
        pose = taken;
        figure.setPose(pose(taken));
        float body = taken == Act.Pose.LIES ? 90 - facing : facing;
        figure.setYRot(body);
        figure.setYBodyRot(body);
        figure.setYHeadRot(body);
    }

    private static Pose pose(Act.Pose pose) {
        return switch (pose) {
            case STANDS -> Pose.STANDING;
            case CROUCHES -> Pose.CROUCHING;
            case LIES -> Pose.SLEEPING;
        };
    }

    private void raise(double height) {
        if (!seated) figure.snapTo(figure.getX(), floor + height, figure.getZ(), figure.getYRot(), 0);
    }

    private void land() {
        if (begun && next < acts.size() && acts.get(next) instanceof Act.Hop) raise(0);
    }

    /** Looks at whoever comes near. */
    private void watch(Optional<ServerPlayer> watcher) {
        if (pose == Act.Pose.LIES) return;
        Player near = watcher.<Player>map(player -> player).orElseGet(() -> figure.level().getNearestPlayer(figure, LOOK));
        Figures.look(figure, facing, near != null && near.distanceToSqr(figure) < LOOK * LOOK ? near : null);
    }

    /** Turns there. False once they do. */
    private boolean face(float yaw) {
        if (seated) {
            float head = facing + Mth.clamp(Mth.wrapDegrees(yaw - facing), -80, 80);
            figure.setYHeadRot(Mth.approachDegrees(figure.getYHeadRot(), head, TURNS));
            return Math.abs(Mth.wrapDegrees(figure.getYHeadRot() - head)) > 1;
        }
        facing = Mth.approachDegrees(facing, yaw, TURNS);
        figure.setYRot(facing);
        figure.setYBodyRot(facing);
        figure.setYHeadRot(facing);
        return Math.abs(Mth.wrapDegrees(facing - yaw)) > 1;
    }

    // ---- what is seen and heard of it, by the same people as the figure

    private void feel(Act.Mood mood, Optional<ServerPlayer> watcher) {
        Vec3 head = figure.position().add(0, figure.getBbHeight() + 0.25, 0);
        switch (mood) {
            case HAPPY -> particles(watcher, ParticleTypes.HAPPY_VILLAGER, head, 7, 0.35, 0.25, 0);
            case ANGRY -> particles(watcher, ParticleTypes.ANGRY_VILLAGER, head, 2, 0.2, 0.1, 0);
            case AFRAID -> particles(watcher, ParticleTypes.SPLASH, head, 14, 0.25, 0.1, 0.1);
            case SAD -> particles(watcher, ParticleTypes.FALLING_WATER, head.add(0, -0.45, 0), 4, 0.15, 0.05, 0);
        }
    }

    private void rustle(Vec3 at, Optional<ServerPlayer> watcher) {
        particles(watcher, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_LEAVES.defaultBlockState()), at.add(0, 0.8, 0), 30, 0.5, 0.5, 0.05);
        sound(watcher, Holder.direct(SoundEvents.AZALEA_LEAVES_BREAK), at, 1.2F, 0.7F);
    }

    private void swirl(Optional<ServerPlayer> watcher) {
        Vec3 at = figure.position().add(0, 1, 0);
        particles(watcher, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_LEAVES.defaultBlockState()), at, 70, 0.3, 0.55, 0.12);
        particles(watcher, ParticleTypes.YELLOW_POPLAR_LEAVES, at.add(0, 0.6, 0), 14, 0.45, 0.5, 0);
        sound(watcher, Holder.direct(SoundEvents.AZALEA_LEAVES_BREAK), at, 1.4F, 1.3F);
    }

    /** From the ground a step before them. */
    private void bits(BlockState state, Optional<ServerPlayer> watcher) {
        Vec3 at = figure.position().add(Vec3.directionFromRotation(0, facing).scale(0.9));
        particles(watcher, new BlockParticleOption(ParticleTypes.BLOCK, state), at.add(0, 0.15, 0), 10, 0.2, 0.08, 0.05);
        sound(watcher, Holder.direct(state.getSoundType().getHitSound()), at, 0.6F, 0.9F);
    }

    private ServerLevel level() {
        return (ServerLevel) figure.level();
    }

    private void particles(Optional<ServerPlayer> watcher, ParticleOptions what, Vec3 at, int count, double wide, double high, double speed) {
        if (watcher.isPresent()) level().sendParticles(watcher.get(), what, false, false, at.x, at.y, at.z, count, wide, high, wide, speed);
        else level().sendParticles(what, at.x, at.y, at.z, count, wide, high, wide, speed);
    }

    private void sound(Optional<ServerPlayer> watcher, Holder<SoundEvent> sound, Vec3 at, float volume, float pitch) {
        if (watcher.isPresent()) hear(watcher.get(), sound, at, volume, pitch);
        else level().playSound(null, BlockPos.containing(at), sound.value(), SoundSource.NEUTRAL, volume, pitch);
    }

    /** Only this player hears it. */
    static void hear(ServerPlayer player, Holder<SoundEvent> sound, Vec3 at, float volume, float pitch) {
        player.connection.send(new ClientboundSoundPacket(sound, SoundSource.NEUTRAL, at.x, at.y, at.z, volume, pitch, player.getRandom().nextLong()));
    }
}
