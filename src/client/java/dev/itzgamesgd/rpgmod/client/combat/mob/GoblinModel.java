package dev.itzgamesgd.rpgmod.client.combat.mob;

import dev.itzgamesgd.rpgmod.combat.fight.Action;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import java.util.function.Function;
import net.minecraft.client.animation.KeyframeAnimation;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** Any goblin: the bones {@code head} and {@code body}, and the animations run, attack and jump. */
public final class GoblinModel extends EntityModel<GoblinRenderState> {
    private static final float DRAWN_HOP = 23;
    /** The tick at which the blow falls in the attack as it was drawn, and how long that is. */
    private static final float DRAWN_STRIKE = 7.2F;
    private static final float DRAWN_ATTACK = 17;
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final KeyframeAnimation run;
    private final KeyframeAnimation attack;
    private final KeyframeAnimation hop;

    public GoblinModel(MobModelFile file) {
        super(file.root());
        Function<String, ModelPart> bones = file.root().createPartLookup();
        head = bones.apply("head");
        body = bones.apply("body");
        rightArm = bones.apply("right_arm");
        leftArm = bones.apply("left_arm");
        run = file.animations().get("run").bake(file.root());
        attack = file.animations().get("attack").bake(file.root());
        hop = file.animations().get("jump").bake(file.root());
    }

    @Override
    public void setupAnim(GoblinRenderState state) {
        super.setupAnim(state);
        head.yRot += state.yRot * Mth.DEG_TO_RAD;
        head.xRot += state.xRot * Mth.DEG_TO_RAD;
        // Breathing, so that it never stands like a statue.
        float breath = Mth.sin(state.ageInTicks * 0.09F);
        body.xRot += 0.03F * breath;
        head.xRot -= 0.03F * breath;
        if (!state.hopping.isStarted()) run.applyWalk(state.walkAnimationPos, state.walkAnimationSpeed, 1.1F, 2.2F);
        if (state.action.none()) attack.apply(state.swinging, state.ageInTicks, state.swingSpeed);
        else act(state.action, state.actionTicks, state.ageInTicks);
        // Drawn for a longer hop than it does.
        hop.apply(state.hopping, state.ageInTicks, DRAWN_HOP / Goblin.HOP_TICKS);
        if (!state.staggered) return;
        // Bent over and swaying.
        body.xRot += 0.35F;
        body.zRot += 0.12F * Mth.sin(state.ageInTicks * 0.35F);
        head.xRot += 0.4F;
    }

    /** What only its kind does (decision 0082). */
    private void act(Action action, float t, float age) {
        float strike = action.strikes().getFirst();
        switch (action.animation()) {
            case "leap" -> leap(t, strike, action.ends(), action.length());
            case "rally" -> {
                float how = Math.min(ease(t / 8), ease((action.length() - t) / 8));
                head.xRot -= 0.65F * how - 0.07F * Mth.sin(age * 2) * how;
                body.xRot -= 0.15F * how;
                rightArm.xRot = Mth.lerp(how, rightArm.xRot, -2.9F + 0.25F * Mth.sin(age * 0.9F));
                leftArm.xRot = Mth.lerp(how, leftArm.xRot, -2.4F);
                leftArm.zRot -= 0.5F * how;
            }
            default -> {
                // The attack as it was drawn, once for every blow.
                float before = 0;
                for (int i = 0; i < action.strikes().size(); i++) {
                    float blow = action.strikes().get(i);
                    boolean last = i == action.strikes().size() - 1;
                    float over = last ? blow + DRAWN_ATTACK - DRAWN_STRIKE : blow + 3;
                    if (t < over) {
                        float drawn = t < blow ? DRAWN_STRIKE * Math.max(0, (t - before) / (blow - before)) : DRAWN_STRIKE + t - blow;
                        attack.apply((long) (drawn * 50), 1);
                        return;
                    }
                    before = over;
                }
            }
        }
    }

    /** Ducks, flies with its arms up and comes down with them. */
    private void leap(float t, float strike, float ends, float length) {
        // One that lands on somebody strikes as it comes down; one that runs into them flies from then on.
        float off = ends > strike ? strike - 1 : strike - 18;
        float lands = Math.max(strike, ends);
        float ducks = Math.min(ease(t / 6), 1 - ease((t - off) / 3));
        float flies = Math.min(ease((t - off) / 4), 1 - ease((t - lands + 2) / 3));
        float down = Math.min(ease((t - lands + 2) / 3), 1 - ease((t - length + 10) / 10));
        body.xRot += 0.6F * ducks - 0.25F * flies + 0.75F * down;
        head.xRot -= 0.4F * ducks;
        rightArm.xRot = Mth.lerp(Math.max(ducks, Math.max(flies, down)), rightArm.xRot, 0.8F * ducks - 2.7F * flies - 0.7F * down);
        leftArm.xRot = Mth.lerp(Math.max(ducks, Math.max(flies, down)), leftArm.xRot, 0.8F * ducks - 2.7F * flies - 0.7F * down);
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
