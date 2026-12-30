package dev.itzgamesgd.rpgmod.combat.fight;

import com.mojang.math.Axis;
import com.mojang.math.Transformation;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** What a fighter has thrown: straight on, meeting whoever is in its way, and back to its hand if the blow says so (decision 0082). */
final class ThrownWeapon extends Display.ItemDisplay {
    /** Blocks each tick. */
    private static final double SPEED = 0.9;
    /** Ticks at the far end, before it turns around. */
    private static final int HANGS = 3;
    /** Degrees each tick. */
    private static final float SPIN = 50;
    private static final float LIES = 35;
    private static final int LONGEST = 100;

    private final Mob from;
    private final Blow blow;
    private final Vec3 way;
    private final float size;
    private final Supplier<List<? extends LivingEntity>> all;
    private final Attacking.Strikes strikes;
    private final Set<UUID> met = new HashSet<>();
    private double gone;
    private int hangs = HANGS;
    private boolean back;

    /** @param size how large it is drawn; what the thrower holds is out of its hand until it is back */
    ThrownWeapon(ServerLevel level, Mob from, ItemStack what, Blow blow, Vec3 way, float size, Supplier<List<? extends LivingEntity>> all, Attacking.Strikes strikes) {
        super(EntityTypes.ITEM_DISPLAY, level);
        this.from = from;
        this.blow = blow;
        this.way = way;
        this.size = size;
        this.all = all;
        this.strikes = strikes;
        setItemStack(what.copy());
        setItemTransform(ItemDisplayContext.NONE);
        setPosRotInterpolationDuration(1);
        setPos(hand());
        if (blow.stone()) setBrightnessOverride(new Brightness(15, 15));
        turn();
        if (blow.shape() == Blow.Shape.RETURNS) from.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
    }

    /** How long it is in the air, if nobody walks and nothing is in its way. */
    static int ticks(Blow blow) {
        int far = (int) Math.ceil(blow.reach() / SPEED);
        return blow.shape() == Blow.Shape.RETURNS ? 2 * far + HANGS : far;
    }

    private Vec3 hand() {
        return from.position().add(0, from.getBbHeight() * 0.55, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) return;
        if (!from.isAlive() || from.isRemoved() || tickCount > LONGEST) {
            end();
            return;
        }
        turn();
        Vec3 before = position();
        // Of magic, a trail is left in the air.
        if (blow.stone()) ((ServerLevel) level()).sendParticles(ParticleTypes.WITCH, before.x, before.y, before.z, 3, 0.08, 0.08, 0.08, 0);
        if (!back) {
            Vec3 after = before.add(way.scale(SPEED));
            HitResult wall = level().clip(new ClipContext(before, after, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (gone >= blow.reach() || wall.getType() != HitResult.Type.MISS) {
                if (blow.shape() == Blow.Shape.THROWN) {
                    end();
                    return;
                }
                if (hangs-- > 0) return;
                back = true;
                met.clear();
                RpgSounds.AXE_THROWN.play((ServerLevel) level(), position(), from.getSoundSource(), 1.5, 0.9);
                return;
            }
            gone += SPEED;
            setPos(after);
        } else {
            Vec3 home = hand().subtract(before);
            if (home.length() <= SPEED) {
                RpgSounds.AXE_CAUGHT.play(from, 1, 1);
                end();
                return;
            }
            setPos(before.add(home.normalize().scale(SPEED)));
        }
        meet(before, position());
    }

    private void meet(Vec3 before, Vec3 after) {
        for (LivingEntity who : all.get()) {
            AABB reached = who.getBoundingBox().inflate(blow.width() / 2);
            if (met.contains(who.getUUID()) || !reached.contains(after) && reached.clip(before, after).isEmpty()) continue;
            met.add(who.getUUID());
            boolean hurt = strikes.strike(blow, who);
            if (isRemoved() || blow.shape() == Blow.Shape.RETURNS) continue;
            // It sticks, or has been struck out of the air.
            ((ServerLevel) level()).sendParticles(ParticleTypes.CRIT, after.x, after.y, after.z, hurt ? 4 : 12, 0.1, 0.1, 0.1, 0.2);
            end();
            return;
        }
    }

    /** It is back in the hand, wherever it was. */
    void end() {
        if (isRemoved()) return;
        if (blow.shape() == Blow.Shape.RETURNS && from.isAlive()) from.setItemSlot(EquipmentSlot.MAINHAND, getItemStack().copy());
        discard();
    }

    private void turn() {
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        Matrix4f how = new Matrix4f().rotate(Axis.YP.rotationDegrees(-yaw));
        // Like a wheel that lies halfway back, or whoever it flies at would only see its edge.
        how.rotate(Axis.XP.rotationDegrees(-LIES)).rotate(Axis.ZP.rotationDegrees(tickCount * SPIN * (back ? -1 : 1))).scale(size);
        setTransformationInterpolationDelay(0);
        setTransformationInterpolationDuration(1);
        setTransformation(new Transformation(how));
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
