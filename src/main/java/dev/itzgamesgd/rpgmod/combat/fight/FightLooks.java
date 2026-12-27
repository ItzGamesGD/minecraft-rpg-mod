package dev.itzgamesgd.rpgmod.combat.fight;

import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What is seen of the players' own blows (decision 0082), and heard when they land (decision 0083). */
public final class FightLooks {
    /** A blow that takes this share of all somebody has, or is this many times the player's usual one, was a strong one. */
    private static final double SHARE = 0.25;
    private static final double TIMES = 1.35;
    private static final int WHITE = 0xFFFFFF;
    /** Where the player's own blade goes, of all that it reaches: whoever is met by it stands farther in. */
    private static final double BLADE = 0.58;
    public static final int GOLD = 0xFFDC82;

    private FightLooks() {
    }

    /** Called once by the combat module. */
    public static void install() {
        PayloadTypeRegistry.clientboundPlay().register(Effect.TYPE, Effect.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(GroundMark.TYPE, GroundMark.CODEC);
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> met(entity, source, taken));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> met(entity, source, entity.getMaxHealth()));
        HitSounds.install();
    }

    private static void met(LivingEntity target, DamageSource source, float damage) {
        if (damage <= 0 || !(source.getDirectEntity() instanceof ServerPlayer player)) return;
        boolean strong = damage >= target.getMaxHealth() * SHARE || damage >= player.getAttributeValue(Attributes.ATTACK_DAMAGE) * TIMES;
        RpgSounds sound = strong ? RpgSounds.HIT_HEAVY : RpgSounds.HIT;
        if (target instanceof Enemy) met(player, target, sound);
        else HitSounds.met(player, target, sound);
    }

    /**
     * A player's blow has met an enemy.
     *
     * @param sound of which kind it was: {@link RpgSounds#HIT}, or a stronger one
     */
    public static void met(ServerPlayer player, LivingEntity target, RpgSounds sound) {
        if (!(target.level() instanceof ServerLevel level)) return;
        HitSounds.met(player, target, sound);
        boolean strong = sound != RpgSounds.HIT;
        // On its body, where whoever strikes it looks, on their side.
        AABB body = target.getBoundingBox();
        Vec3 eyes = player.getEyePosition();
        Vec3 look = eyes.add(player.getLookAngle().scale(eyes.distanceTo(body.getCenter())));
        Vec3 near = new Vec3(Math.clamp(look.x, body.minX, body.maxX), Math.clamp(look.y, body.minY + 0.3, body.maxY - 0.1), Math.clamp(look.z, body.minZ, body.maxZ));
        Vec3 at = near.add(eyes.subtract(near).normalize().scale(0.15));
        Vec3 way = target.position().subtract(player.position());
        new Effect(strong ? Effect.Kind.HEAVY_HIT : Effect.Kind.HIT, target.getId(), player.getId(), at, (float) Math.toDegrees(Math.atan2(-way.x, way.z)), 0, 0,
                strong ? 1.1F : 0.7F, 0, strong ? GOLD : WHITE).show(level);
    }

    /** The player's guard has turned a blow aside. */
    public static void parried(ServerPlayer player, LivingEntity from) {
        Vec3 eyes = player.getEyePosition();
        Vec3 way = from.getEyePosition().subtract(eyes);
        Vec3 at = eyes.add(way.normalize().scale(Math.min(1.2, way.length()))).add(0, -0.25, 0);
        new Effect(Effect.Kind.PARRY, from.getId(), player.getId(), at, (float) Math.toDegrees(Math.atan2(-way.x, way.z)), 0, 0, 1.5F, 0, 0xFFF0B4).show(player.level());
    }

    /**
     * The player's weapon goes through the air.
     *
     * @param back whether it goes from the left to the right
     */
    public static void swing(ServerPlayer player, boolean back, double reach, double degrees, int color) {
        cut(player, 0.6, reach, degrees, back ? -30 : 26, player.getXRot() - 14, color);
    }

    /**
     * Something cuts through the air around the player.
     *
     * @param below their eyes, or they would only see its edge
     * @param tilt  how far it leans to the side, in degrees; below 0 it goes from the left to the right
     */
    public static void cut(ServerPlayer player, double below, double reach, double degrees, double tilt, double pitch, int color) {
        new Effect(Effect.Kind.SLASH, player.getId(), player.getId(), player.getEyePosition().add(0, -below, 0), player.getYRot(), (float) pitch, (float) tilt,
                (float) (BLADE * reach), (float) degrees, color).show(player.level());
    }

    /**
     * A wave from the player's blade.
     *
     * @param step how far it has come since the last tick
     */
    public static void wave(ServerPlayer player, Vec3 at, Vec3 step, double width, int color) {
        float yaw = (float) Math.toDegrees(Math.atan2(-step.x, step.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(step.y, step.horizontalDistance()));
        new Effect(Effect.Kind.WAVE, player.getId(), player.getId(), at, yaw, pitch, 0, (float) width / 2, (float) step.length(), color).show(player.level());
    }
}
