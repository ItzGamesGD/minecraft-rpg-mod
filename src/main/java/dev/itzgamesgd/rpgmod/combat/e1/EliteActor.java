package dev.itzgamesgd.rpgmod.combat.e1;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * The elite in the world: a vanilla mob with its own AI switched off, moved and turned by E1 every tick according
 * to {@link EliteBrain}. It stays on the arena floor (the arena is flat).
 */
public final class EliteActor {
    private final Mob mob;
    private final double floorY;
    private final Vec3 center;
    private final double radius;
    private float yaw;

    private EliteActor(Mob mob, double floorY, Vec3 center, double radius, float yaw) {
        this.mob = mob;
        this.floorY = floorY;
        this.center = center;
        this.radius = radius;
        this.yaw = yaw;
    }

    /** Spawns the configured mob at {@code at}. Used by runs and by the GameTest. */
    public static EliteActor spawn(ServerLevel level, E1Config.Elite elite, Vec3 at, float yaw, Vec3 center,
            double radius) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(elite.entity()));
        Entity entity = type.create(level, EntitySpawnReason.COMMAND);
        if (!(entity instanceof Mob mob)) {
            if (entity != null) {
                entity.discard();
            }
            throw new IllegalArgumentException("E1 elite entity " + elite.entity() + " is not a mob");
        }
        mob.setPos(at.x, at.y, at.z);
        mob.setNoAi(true);
        mob.setPersistenceRequired();
        AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(elite.maxHealth());
        }
        AttributeInstance knockback = mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (knockback != null) {
            knockback.setBaseValue(1.0);
        }
        mob.setHealth((float) elite.maxHealth());
        Item held = BuiltInRegistries.ITEM.getValue(Identifier.parse(elite.heldItem()));
        mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(held));
        mob.setCustomName(Component.literal(elite.name()));
        mob.setCustomNameVisible(true);
        EliteActor actor = new EliteActor(mob, at.y, center, radius, yaw);
        actor.face(yaw);
        level.addFreshEntity(mob);
        return actor;
    }

    public Mob mob() {
        return mob;
    }

    public float yaw() {
        return yaw;
    }

    public Vec3 position() {
        return mob.position();
    }

    public void face(float newYaw) {
        yaw = newYaw;
        mob.setYRot(newYaw);
        mob.setYHeadRot(newYaw);
        mob.setYBodyRot(newYaw);
    }

    public void faceToward(Vec3 target) {
        Vec3 p = mob.position();
        face(Shapes.yawToward(p.x, p.z, target.x, target.z));
    }

    /** Moves along the current facing, staying inside the arena. */
    public void moveForward(double distance) {
        if (distance <= 0) {
            return;
        }
        Vec3 p = mob.position();
        double x = p.x + Shapes.forwardX(yaw) * distance;
        double z = p.z + Shapes.forwardZ(yaw) * distance;
        double dx = x - center.x;
        double dz = z - center.z;
        double fromCenter = Math.hypot(dx, dz);
        double limit = radius - 1.0;
        if (fromCenter > limit) {
            x = center.x + dx / fromCenter * limit;
            z = center.z + dz / fromCenter * limit;
        }
        mob.setPos(x, floorY, z);
    }

    public void swing() {
        mob.swing(InteractionHand.MAIN_HAND);
    }

    public boolean alive() {
        return mob.isAlive() && !mob.isRemoved();
    }

    public float healthFraction() {
        return Math.max(0f, mob.getHealth() / mob.getMaxHealth());
    }

    public void remove() {
        if (!mob.isRemoved()) {
            mob.discard();
        }
    }
}
