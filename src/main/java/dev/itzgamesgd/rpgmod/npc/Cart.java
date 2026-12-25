package dev.itzgamesgd.rpgmod.npc;

import dev.itzgamesgd.rpgmod.core.interact.Fixture;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * A merchant's cart with its horse and driver, drawn with display entities (decision 0071). It has no wheels that carry
 * it: whoever leads it puts it a little further every tick. Forward is the yaw's direction.
 */
final class Cart {
    /** Whatever of it a chunk was saved with is recognized by this. */
    static final Fixture FIXTURE = new Fixture("escort");
    static final String TAG = "rpgmod.escort.";
    private static final String ID = "cart";
    /** The client draws a step over as many ticks as it does for a horse. */
    private static final int GLIDE = 3;
    private static final double HORSE = 3.3;
    private static final double BENCH = 0.95;
    private static final double BENCH_UP = 1.32;
    private static final float WHEEL = 0.46F;

    /** Sits on the bench. Enemies go for them, and it is the cart that suffers. */
    static final class Driver extends Mannequin {
        private int blows;

        private Driver(ServerLevel level) {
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

    private final ServerLevel level;
    private final List<Entity> body = new ArrayList<>();
    private final List<Entity> last = new ArrayList<>();
    private final Entity seat;
    private final Driver driver;
    private final Mob horse;

    Cart(ServerLevel level, Vec3 at, float yaw, Escort.Driver who) {
        this.level = level;
        BlockPos column = BlockPos.containing(at);
        for (int side = -1; side <= 1; side += 2) {
            part(column, "minecraft:spruce_planks", 0.1F, 0.45F, 2.6F, side * 0.75F, 1.12F, 0);
            part(column, "minecraft:stripped_spruce_log", 0.09F, 0.09F, 2.3F, side * 0.42F, 0.9F, 2.35F);
            for (float z : new float[] {-0.85F, 0.85F}) wheel(column, side * 0.93F, z);
        }
        part(column, "minecraft:spruce_planks", 1.6F, 0.14F, 2.6F, 0, 0.83F, 0);
        part(column, "minecraft:spruce_planks", 1.6F, 0.45F, 0.1F, 0, 1.12F, 1.25F);
        part(column, "minecraft:spruce_planks", 1.6F, 0.25F, 0.1F, 0, 1.02F, -1.25F);
        for (float z : new float[] {-0.85F, 0.85F}) part(column, "minecraft:stripped_spruce_log[axis=x]", 1.8F, 0.12F, 0.12F, 0, WHEEL, z);
        part(column, "minecraft:spruce_planks", 1.5F, 0.1F, 0.45F, 0, 1.4F, (float) BENCH);
        part(column, "minecraft:lantern", 0.7F, 0.7F, 0.7F, 0.72F, 1.7F, 1.25F);
        // The load: steel, a few barrels and sacks, and at the very back what everyone is after.
        part(column, "minecraft:barrel[facing=up]", 0.62F, 0.7F, 0.62F, -0.36F, 1.25F, 0.25F);
        part(column, "minecraft:barrel[facing=up]", 0.62F, 0.7F, 0.62F, 0.36F, 1.25F, 0.2F);
        part(column, "minecraft:iron_block", 0.6F, 0.24F, 0.5F, -0.36F, 1.02F, -0.38F);
        part(column, "minecraft:iron_block", 0.5F, 0.22F, 0.42F, -0.38F, 1.25F, -0.38F);
        part(column, "minecraft:hay_block", 0.6F, 0.5F, 0.5F, 0.38F, 1.15F, -0.4F);
        last.add(part(column, "minecraft:spruce_planks", 0.9F, 0.3F, 0.5F, 0, 1.05F, -0.93F));
        last.add(part(column, "minecraft:amethyst_block", 0.74F, 0.3F, 0.36F, 0, 1.14F, -0.93F));
        last.add(part(column, "minecraft:amethyst_cluster[facing=up]", 0.6F, 0.5F, 0.5F, 0.05F, 1.52F, -0.93F));
        seat = part(column, "minecraft:air", 1, 1, 1, 0, 0, 0);
        horse = EntityTypes.HORSE.create(level, EntitySpawnReason.EVENT);
        horse.setNoAi(true);
        horse.setSilent(true);
        horse.setPermanentlyInvulnerable(true);
        horse.setPersistenceRequired();
        horse.addTag(TAG + ID);
        horse.snapTo(at.x, at.y, at.z, yaw, 0);
        level.addFreshEntity(horse);
        driver = new Driver(level);
        Figures.dress(driver, Optional.of(who.skin()), Optional.empty(), false);
        driver.setCustomName(Component.translatable(who.name()));
        driver.setCustomNameVisible(true);
        driver.snapTo(at.x, at.y, at.z, yaw, 0);
        driver.startRiding(seat, true, false);
        level.addFreshEntity(driver);
    }

    /** A block of that size around its middle, in blocks from the middle of the cart's floor: to the left, up and ahead. */
    private Entity part(BlockPos column, String block, float width, float height, float length, float x, float y, float z) {
        return part(column, block, new float[] {width, height, length}, new float[] {x - width / 2, y - height / 2, z - length / 2}, Fixture.STRAIGHT);
    }

    private Entity part(BlockPos column, String block, float[] size, float[] corner, float[] turned) {
        Entity part = FIXTURE.block(level, ID, column, 0, block, size, corner, turned, false, GLIDE);
        body.add(part);
        return part;
    }

    /** Two squares, one turned by half a corner, look round enough. */
    private void wheel(BlockPos column, float x, float z) {
        float side = WHEEL * (float) Math.sqrt(2);
        part(column, "minecraft:dark_oak_planks", 0.12F, side, side, x, WHEEL, z);
        // Turned around its low edge, its middle is straight above that.
        float half = (float) Math.sin(Math.PI / 8);
        float[] turned = {half, 0, 0, (float) Math.cos(Math.PI / 8)};
        part(column, "minecraft:dark_oak_planks", new float[] {0.11F, side, side}, new float[] {x - 0.055F, WHEEL, z - side * (float) Math.sqrt(2) / 2}, turned);
        part(column, "minecraft:iron_block", 0.16F, 0.18F, 0.18F, x, WHEEL, z);
    }

    /** Whether an entity is part of this one. */
    boolean owns(Entity entity) {
        return entity == horse || entity == driver || body.contains(entity);
    }

    Driver driver() {
        return driver;
    }

    Entity horse() {
        return horse;
    }

    /** How many blows it has taken. */
    int blows() {
        return driver.blows;
    }

    void mend() {
        driver.blows = 0;
    }

    /** What lay at the back is gone. */
    void robbed() {
        last.forEach(Entity::discard);
        body.removeAll(last);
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
        for (Entity part : body) if (part != seat) part.snapTo(at.x, at.y, at.z, yaw, pitch);
        Vec3 bench = at.add(ahead(yaw).scale(BENCH)).add(0, BENCH_UP - BENCH * Math.sin(Math.toRadians(pitch)), 0);
        seat.snapTo(bench.x, bench.y, bench.z, yaw, 0);
        driver.setYRot(yaw);
        driver.setYBodyRot(yaw);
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
        Figures.look(driver, yaw, at instanceof Player player ? player : null);
    }

    void discard() {
        driver.discard();
        horse.discard();
        body.forEach(Entity::discard);
        body.clear();
        last.clear();
    }
}
