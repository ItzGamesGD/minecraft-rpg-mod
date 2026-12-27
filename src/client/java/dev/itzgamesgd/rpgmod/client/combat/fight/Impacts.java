package dev.itzgamesgd.rpgmod.client.combat.fight;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** How a blow is felt: whoever was struck stops for a moment, shivers and leans back, and the picture shakes with a heavy one (decision 0082). */
public final class Impacts {
    private static final RenderStateDataKey<Struck> KEY = RenderStateDataKey.create(() -> "rpgmod struck");
    /** Ticks for which one leans away from a blow. */
    private static final float LEANS = 7;

    /** @param yaw which way the blow went */
    private record Impact(float since, boolean strong, float yaw) {
    }

    /** What is seen of one now. */
    private record Struck(float lean, float shiver, float yaw, float flash) {
    }

    private static final Map<Integer, Impact> STRUCK = new HashMap<>();
    /** Of the player's own arm: when it was stopped, for how long, and how far through its swing it was then, or less than 0. */
    private static float heldSince = -100;
    private static float heldFor;
    private static float heldAt = -1;
    private static float shakenSince = -100;
    private static float shakenFor = 1;
    private static float shaken;

    private Impacts() {
    }

    static void clear() {
        STRUCK.clear();
        heldSince = shakenSince = -100;
    }

    static void struck(int entity, boolean strong, float yaw) {
        float now = FightEffects.now();
        STRUCK.values().removeIf(old -> now - old.since > 20);
        Impact last = STRUCK.get(entity);
        // A strong one is not made weaker by another that comes with it.
        if (last != null && last.strong && now - last.since < 2) return;
        STRUCK.put(entity, new Impact(now, strong, yaw));
    }

    /** Stops the player's own arm in what it has met. */
    static void hold(float ticks) {
        if (FightEffects.now() - heldSince < 1 && heldFor > ticks) return;
        heldSince = FightEffects.now();
        heldFor = ticks;
        heldAt = -1;
    }

    /** @param degrees how far it tilts at most */
    static void shake(float degrees, float ticks) {
        float left = 1 - (FightEffects.now() - shakenSince) / shakenFor;
        if (left > 0 && shaken * left > degrees) return;
        shakenSince = FightEffects.now();
        shakenFor = ticks;
        shaken = degrees;
    }

    /** How far an arm is seen through its swing: it stops for a moment and then catches up. */
    public static float swing(float real) {
        float t = FightEffects.now() - heldSince;
        if (t < 0 || t > 2 * heldFor || real <= 0) return real;
        if (heldAt < 0) heldAt = real;
        return Mth.lerp(Mth.clamp(t / heldFor - 1, 0, 1), Math.min(heldAt, real), real);
    }

    /** Lets the picture shake as much as the game's option for being hurt allows. */
    public static void shake(PoseStack pose) {
        float t = FightEffects.now() - shakenSince;
        if (t < 0 || t >= shakenFor) return;
        float how = shaken * (1 - t / shakenFor) * Minecraft.getInstance().options.damageTiltStrength().get().floatValue();
        pose.rotateDegrees(Axis.ZP, how * Mth.sin(t * 2.9F));
        pose.rotateDegrees(Axis.XP, 0.7F * how * Mth.sin(t * 3.7F + 1));
    }

    /**
     * Notes in what is drawn of somebody how they were struck. Call it last.
     *
     * @return how many ticks what they do has to be drawn behind the time
     */
    public static float extract(Entity entity, LivingEntityRenderState state) {
        Impact impact = STRUCK.get(entity.getId());
        float t = impact == null ? 100 : FightEffects.now() - impact.since;
        if (t < 0 || t > LEANS) {
            state.setData(KEY, null);
            return 0;
        }
        float how = 1 - t / LEANS;
        state.setData(KEY, new Struck((impact.strong ? 13 : 7) * how * how * Math.min(1, t + 0.4F), (impact.strong ? 0.07F : 0.04F) * how * Mth.sin(t * 5), impact.yaw,
                impact.strong ? Mth.clamp(1 - t / 2.5F, 0, 1) * 0.75F : 0));
        float stops = impact.strong ? 2.2F : 1;
        float lag = t < stops ? t : Math.max(0, 2 * stops - t);
        state.ageInTicks -= lag;
        return lag;
    }

    public static void apply(LivingEntityRenderState state, PoseStack pose) {
        Struck struck = state.getData(KEY);
        if (struck == null) return;
        pose.rotateDegrees(Axis.YP, -struck.yaw);
        pose.translate(struck.shiver, 0, 0);
        pose.rotateDegrees(Axis.XP, struck.lean);
        pose.rotateDegrees(Axis.YP, struck.yaw);
    }

    /** How white they are, from 0 to 1. */
    public static float flash(LivingEntityRenderState state) {
        Struck struck = state.getData(KEY);
        return struck == null ? 0 : struck.flash;
    }
}
