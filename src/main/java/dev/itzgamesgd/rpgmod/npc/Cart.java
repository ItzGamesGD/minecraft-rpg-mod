package dev.itzgamesgd.rpgmod.npc;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * A cart with its horse and whoever drives it, drawn with {@link Prop}s (decisions 0071 and 0081). It has no wheels that
 * carry it: whoever leads it puts it a little further every tick. Forward is the yaw's direction.
 */
final class Cart {
    /** The client draws a step over as many ticks as it does for a horse. */
    private static final int GLIDE = 3;
    private static final double HORSE = 3.3;
    private static final double BENCH = 0.95;
    private static final double BENCH_UP = 1.32;

    /** Sits on the bench of a cart that can be attacked. Enemies go for them, and it is the cart that suffers. */
    static final class Driver extends Mannequin {
        private int blows;

        Driver(ServerLevel level) {
            super(EntityTypes.MANNEQUIN, level);
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }

        @Override
        public boolean canBeSeenAsEnemy() {
            return true;
        }

        @Override
        public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
            if (!(source.getEntity() instanceof Mob)) return false;
            blows++;
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.NEUTRAL, 0.5F, 1.2F);
            return true;
        }
    }

    private final List<Display> body = new ArrayList<>();
    private final List<Display> last = new ArrayList<>();
    private final Shown.Block seat;
    private final Shown.Steed horse;
    private final Mannequin driver;

    /**
     * @param only   who sees it, or empty for everyone
     * @param props  it is made of these
     * @param last   what lies at its very back, and may be taken from it
     * @param driver not in the world yet
     */
    Cart(ServerLevel level, Optional<UUID> only, List<Prop> props, Optional<Prop> last, String horse, Mannequin driver, Vec3 at, float yaw) {
        props.forEach(prop -> body.addAll(prop.build(level, only, GLIDE)));
        last.ifPresent(prop -> this.last.addAll(prop.build(level, only, GLIDE)));
        this.driver = driver;
        this.horse = new Shown.Steed(level, only, horse);
        seat = new Shown.Block(level, only);
        seat.setPosRotInterpolationDuration(GLIDE);
        Vec3 pulls = at.add(ahead(yaw).scale(HORSE));
        put(at, yaw, 0, pulls, yaw);
        parts().forEach(level::addFreshEntity);
        level.addFreshEntity(this.horse);
        level.addFreshEntity(seat);
        driver.snapTo(seat.getX(), seat.getY(), seat.getZ(), yaw, 0);
        driver.startRiding(seat, true, false);
        level.addFreshEntity(driver);
    }

    private List<Display> parts() {
        List<Display> all = new ArrayList<>(body);
        all.addAll(last);
        return all;
    }

    /** Whether an entity is part of this one. */
    boolean owns(Entity entity) {
        return entity == horse || entity == driver;
    }

    Mannequin driver() {
        return driver;
    }

    Entity horse() {
        return horse;
    }

    /** Has the driver on the bench again. */
    void mount() {
        if (driver.getVehicle() == seat) return;
        driver.startRiding(seat, true, false);
    }

    /** How many blows it has taken. */
    int blows() {
        return driver instanceof Driver attacked ? attacked.blows : 0;
    }

    void mend() {
        if (driver instanceof Driver attacked) attacked.blows = 0;
    }

    /** What lay at the back is gone. */
    void robbed() {
        last.forEach(Entity::discard);
        last.clear();
    }

    /**
     * Puts it there.
     *
     * @param at    the middle between its wheels, on the ground
     * @param pitch how far down it leans ahead, in degrees
     * @param pulls where the horse goes, and which way
     */
    void put(Vec3 at, float yaw, float pitch, Vec3 pulls, float pullsYaw) {
        for (Display part : parts()) part.snapTo(at.x, at.y, at.z, yaw, pitch);
        Vec3 bench = at.add(ahead(yaw).scale(BENCH)).add(0, BENCH_UP - BENCH * Math.sin(Math.toRadians(pitch)), 0);
        seat.snapTo(bench.x, bench.y, bench.z, yaw, 0);
        if (driver.getVehicle() == seat) {
            driver.setYRot(yaw);
            driver.setYBodyRot(yaw);
        }
        horse.snapTo(pulls.x, pulls.y, pulls.z, pullsYaw, 0);
        horse.setYHeadRot(pullsYaw);
        horse.setYBodyRot(pullsYaw);
    }

    /** How far ahead of the cart's middle the horse goes. */
    static double reins() {
        return HORSE;
    }

    static Vec3 ahead(float yaw) {
        return Vec3.directionFromRotation(0, yaw);
    }

    /** The driver looks at someone, or ahead. */
    void look(LivingEntity at, float yaw) {
        if (driver.getVehicle() == seat) Figures.look(driver, yaw, at instanceof Player player ? player : null);
    }

    /** Gives whoever drives a name to be read. */
    static Mannequin named(Mannequin driver, String name) {
        driver.setCustomName(Component.translatable(name));
        driver.setCustomNameVisible(true);
        return driver;
    }

    void discard() {
        driver.discard();
        horse.discard();
        seat.discard();
        parts().forEach(Entity::discard);
        body.clear();
        last.clear();
    }
}
