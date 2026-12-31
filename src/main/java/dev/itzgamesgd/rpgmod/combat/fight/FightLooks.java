package dev.itzgamesgd.rpgmod.combat.fight;

import dev.itzgamesgd.rpgmod.core.RuneLookup;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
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

    /** What the light around a picture and the splinters of a blow are coloured with, for each kind of rune. */
    private static final Map<String, Integer> COLORS = Map.of("fire", 0xFF8A3C, "lightning", 0xFFC800, "wind", 0x62E09A, "ice", 0x7CCBFF);

    /** What burns or crackles on where somebody has dashed. */
    private static final Map<String, String> WAKES = Map.of("fire", "flame_fire", "lightning", "shock_lightning", "wind", "gust_wind", "ice", "mist_ice");

    private static Supplier<Optional<RuneLookup>> runes = Optional::empty;

    private FightLooks() {
    }

    /** Called once by the combat module. */
    public static void install(Supplier<Optional<RuneLookup>> lookup) {
        runes = lookup;
        PayloadTypeRegistry.clientboundPlay().register(Effect.TYPE, Effect.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(GroundMark.TYPE, GroundMark.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(GroundField.TYPE, GroundField.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Lasting.TYPE, Lasting.CODEC);
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> met(entity, source, taken));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> met(entity, source, entity.getMaxHealth()));
        HitSounds.install();
    }

    /** {@code fire}, {@code lightning}, {@code wind}, {@code ice}, or empty without a rune. */
    private static String rune(ServerPlayer player) {
        return ItemMarks.classWeapon(player.getMainHandItem()).isEmpty() ? "" : runes.get().map(lookup -> lookup.looks(player)).orElse("");
    }

    /** That picture as the player's rune has it. Without one there is only light. */
    private static String withRune(ServerPlayer player, String picture) {
        String rune = rune(player);
        return rune.isEmpty() || picture.isEmpty() ? "" : picture + "_" + rune;
    }

    private static int color(ServerPlayer player, int without) {
        return COLORS.getOrDefault(rune(player), without);
    }

    private static void met(LivingEntity target, DamageSource source, float damage) {
        if (damage <= 0 || !(source.getDirectEntity() instanceof ServerPlayer player)) return;
        boolean strong = damage >= target.getMaxHealth() * SHARE || damage >= player.getAttributeValue(Attributes.ATTACK_DAMAGE) * TIMES;
        RpgSounds sound = strong ? RpgSounds.HIT_HEAVY : RpgSounds.HIT;
        if (target instanceof Enemy) met(player, target, sound, "");
        else HitSounds.met(player, target, sound);
    }

    /**
     * A player's blow has met an enemy.
     *
     * @param sound   of which kind it was: {@link RpgSounds#HIT}, or a stronger one
     * @param picture what else is seen of it with a rune, such as {@code counter}, or empty
     */
    public static void met(ServerPlayer player, LivingEntity target, RpgSounds sound, String picture) {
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
                strong ? 1.1F : 0.7F, 0, color(player, strong ? GOLD : WHITE), withRune(player, picture)).show(level);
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
        cut(player, 0.6, reach, degrees, back ? -30 : 26, player.getXRot() - 14, color(player, color), withRune(player, "slash"));
    }

    /**
     * Something cuts through the air around the player.
     *
     * @param below their eyes, or they would only see its edge
     * @param tilt  how far it leans to the side, in degrees; below 0 it goes from the left to the right
     * @param look  the name of its picture, or empty if it is only light
     */
    public static void cut(ServerPlayer player, double below, double reach, double degrees, double tilt, double pitch, int color, String look) {
        new Effect(Effect.Kind.SLASH, player.getId(), player.getId(), player.getEyePosition().add(0, -below, 0), player.getYRot(), (float) pitch, (float) tilt,
                (float) (BLADE * reach), (float) degrees, color, look).show(player.level());
    }

    /** The third blow in a row, wide: its picture is the same with and without a rune, but for what it is made of. */
    public static void wide(ServerPlayer player, double reach, double degrees, double tilt, int color) {
        String rune = withRune(player, "wide_slash");
        cut(player, 0.5, reach, degrees, tilt, 0, color(player, color), rune.isEmpty() ? "wide_slash" : rune);
    }

    /** A blade thrust straight ahead of the player, or as far up or down as they look, or what goes with it. */
    public static void thrust(ServerPlayer player, Effect.Kind kind, double reach, int color, String look) {
        new Effect(kind, player.getId(), player.getId(), player.getEyePosition().add(0, -0.45, 0), player.getYRot(), Math.clamp(player.getXRot(), -30, 30), 0, (float) reach, 1.2F, color, look).show(player.level());
    }

    /** Something around the player that comes in so many pieces. */
    public static void around(ServerPlayer player, Effect.Kind kind, double reach, int count, int color, String look) {
        new Effect(kind, player.getId(), player.getId(), player.position(), player.getYRot(), 0, 0, (float) reach, count, color, look).show(player.level());
    }

    /** Lightning from there to there. */
    public static void bolt(ServerPlayer player, Vec3 from, Vec3 to) {
        Vec3 way = to.subtract(from);
        new Effect(Effect.Kind.BOLT, player.getId(), player.getId(), from, (float) Math.toDegrees(Math.atan2(-way.x, way.z)), (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())), 0,
                (float) way.length(), 0, COLORS.get("lightning"), "bolt_lightning").show(player.level());
    }

    /** The same, but it opens only so many degrees ahead of them. */
    public static void ahead(ServerPlayer player, Effect.Kind kind, double reach, int count, double degrees, int color, String look) {
        new Effect(kind, player.getId(), player.getId(), player.position(), player.getYRot(), 0, (float) degrees, (float) reach, count, color, look).show(player.level());
    }

    /** Fire leaps up at somebody, or splinters of ice fly off them. */
    public static void bursts(ServerPlayer player, LivingEntity target, String rune) {
        new Effect(Effect.Kind.HIT, target.getId(), player.getId(), target.getBoundingBox().getCenter(), player.getYRot(), 0, 0, 0.9F, 0, COLORS.get(rune), "burst_" + rune).show(player.level());
    }

    /** Ice shoots up under somebody. */
    public static void spikes(ServerPlayer player, LivingEntity target, int count) {
        new Effect(Effect.Kind.SPIKES, target.getId(), player.getId(), target.position(), player.getYRot(), 0, 0, 0.35F + target.getBbWidth() / 2, count, COLORS.get("ice"), "").show(player.level());
    }

    /** Air is drawn to a spot from as far as that. */
    public static void vortex(ServerPlayer player, Vec3 at, double reach, int color, String look) {
        new Effect(Effect.Kind.VORTEX, player.getId(), player.getId(), at, player.getYRot(), 0, 0, (float) reach, 0, color, look).show(player.level());
    }

    /** What a dash with a rune leaves behind on the way from there. */
    public static void trail(ServerPlayer player, Vec3 from) {
        String look = withRune(player, "trail");
        Vec3 way = player.position().subtract(from);
        // Whoever was put somewhere else has not dashed there.
        if (look.isEmpty() || way.horizontalDistance() < 0.1 || way.length() > 6) return;
        trail(player, Effect.Kind.TRAIL, from, way, look);
        if (WAKES.containsKey(rune(player))) trail(player, Effect.Kind.WAKE, from, way, WAKES.get(rune(player)));
    }

    private static void trail(ServerPlayer player, Effect.Kind kind, Vec3 from, Vec3 way, String look) {
        new Effect(kind, player.getId(), player.getId(), from, (float) Math.toDegrees(Math.atan2(-way.x, way.z)), (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())), 0,
                (float) way.length(), 0, color(player, WHITE), look).show(player.level());
    }

    /** Something heavy of the player's meets the ground there. Black is no light at all: only the ground flies up. */
    public static void slam(ServerPlayer player, Vec3 at, double reach, int color) {
        Effect.of(Effect.Kind.SLAM, player, at, reach, color == 0 ? 0 : color(player, color)).show(player.level());
    }

    /** Something of the player's will come down there from above, and reach that far. */
    public static void falls(ServerPlayer player, Vec3 at, double reach, int color) {
        Effect.of(Effect.Kind.FALLS, player, at, reach, color(player, color)).show(player.level());
    }

    /**
     * A wave from the player's blade.
     *
     * @param step how far it has come since the last tick
     * @param leans how far it is turned on its edge, in degrees
     * @param look the name of its picture, or empty for the one of the player's rune
     * @return whether it has a picture
     */
    public static boolean wave(ServerPlayer player, Vec3 at, Vec3 step, double width, double leans, int color, String look) {
        String picture = look.isEmpty() ? withRune(player, "blade") : look;
        float yaw = (float) Math.toDegrees(Math.atan2(-step.x, step.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(step.y, step.horizontalDistance()));
        new Effect(Effect.Kind.WAVE, player.getId(), player.getId(), at, yaw, pitch, (float) leans, (float) width / 2, (float) step.length(), color(player, color), picture).show(player.level());
        return !picture.isEmpty();
    }
}
