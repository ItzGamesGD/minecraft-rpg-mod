package dev.itzgamesgd.rpgmod.client.combat.mob;

import dev.itzgamesgd.rpgmod.combat.fight.Action;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import java.util.function.Function;
import net.minecraft.client.animation.KeyframeAnimation;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** Any goblin or orc: the bones {@code head} and {@code body}, and the animations run, attack and jump. */
public final class GoblinModel extends EntityModel<GoblinRenderState> {
    private static final float DRAWN_HOP = 23;
    /** The tick at which the blow falls in the attack as it was drawn, and how long that is. */
    private static final float DRAWN_STRIKE = 7.2F;
    private static final float DRAWN_ATTACK = 17;
    /** From where a model begins down to its feet. */
    private static final float TALL = 24;
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    /** What only some of them have, or null. */
    private final ModelPart trunk;
    private final ModelPart rightElbow;
    private final ModelPart leftElbow;
    private final ModelPart[] thighs;
    private final ModelPart[] shins;
    private final KeyframeAnimation run;
    private final KeyframeAnimation attack;
    private final KeyframeAnimation hop;
    private final KeyframeAnimation roar;
    private final float roarLength;
    private final KeyframeAnimation hewAnim;

    public GoblinModel(MobModelFile file) {
        super(file.root());
        Function<String, ModelPart> bones = file.root().createPartLookup();
        head = bones.apply("head");
        body = bones.apply("body");
        rightArm = bones.apply("right_arm");
        leftArm = bones.apply("left_arm");
        trunk = bones.apply("root");
        rightElbow = bones.apply("right_elbow");
        leftElbow = bones.apply("left_elbow");
        thighs = new ModelPart[] {bones.apply("right_thigh"), bones.apply("left_thigh")};
        shins = new ModelPart[] {bones.apply("right_shin"), bones.apply("left_shin")};
        run = file.animations().get("run").bake(file.root());
        attack = file.animations().get("attack").bake(file.root());
        hop = file.animations().get("jump").bake(file.root());
        var roarDef = file.animations().get("roar");
        roar = roarDef != null ? roarDef.bake(file.root()) : null;
        roarLength = roarDef != null ? roarDef.lengthInSeconds() : 0;
        var hewDef = file.animations().get("hew");
        hewAnim = hewDef != null ? hewDef.bake(file.root()) : null;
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
        boolean keyframedAction = !state.action.none()
                && ((roar != null && state.action.animation().equals("rally"))
                        || (hewAnim != null && state.action.animation().equals("hew")));
        if (!state.hopping.isStarted() && !keyframedAction) run.applyWalk(state.walkAnimationPos, state.walkAnimationSpeed, 1.1F, 2.2F);
        if (state.action.none()) attack.apply(state.swinging, state.ageInTicks, state.swingSpeed);
        else act(state.action, state.actionTicks, state.ageInTicks);
        // Drawn for a longer hop than it does.
        hop.apply(state.hopping, state.ageInTicks, DRAWN_HOP / Goblin.HOP_TICKS);
        // In front of its chest, and it looks over the rim.
        leftArm.x -= 5.5F * state.raised;
        leftArm.z -= 3 * state.raised;
        leftArm.y -= 1.5F * state.raised;
        leftArm.xRot = Mth.lerp(state.raised, leftArm.xRot, 0.1F);
        leftArm.zRot = Mth.lerp(state.raised, leftArm.zRot, 0);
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
                if (roar != null) {
                    roar.apply((long) (t * (roarLength * 20 / action.length()) * 50), 1);
                    return;
                }
                float how = Math.min(ease(t / 8), ease((action.length() - t) / 8));
                head.xRot -= 0.65F * how - 0.07F * Mth.sin(age * 2) * how;
                body.xRot -= 0.15F * how;
                rightArm.xRot = Mth.lerp(how, rightArm.xRot, -2.9F + 0.25F * Mth.sin(age * 0.9F));
                leftArm.xRot = Mth.lerp(how, leftArm.xRot, -2.4F);
                leftArm.zRot -= 0.5F * how;
            }
            case "hew" -> {
                if (hewAnim != null) hewAnim.apply((long) (t * 50), 1);
                else hew(t, strike, action.length());
            }
            case "hurl" -> {
                float back = Math.min(ease(t / 10), 1 - ease((t - strike + 3) / 4));
                float over = Math.min(ease((t - strike + 3) / 4), 1 - ease((t - strike - 5) / 10));
                body.yRot += 0.6F * back - 0.5F * over;
                body.xRot += 0.35F * over - 0.15F * back;
                rightArm.xRot = Mth.lerp(Math.max(back, over), rightArm.xRot, -1.0F * over + 0.25F * back);
                rightArm.zRot += 1.3F * back;
                rightArm.xRot -= 0.9F * back;
                leftArm.xRot -= 1.2F * back;
            }
            case "bash" -> {
                float back = Math.min(ease(t / 8), 1 - ease((t - strike + 5) / 4));
                float over = Math.min(ease((t - strike + 5) / 4), 1 - ease((t - strike - 6) / 12));
                body.xRot += 0.3F * back + 0.25F * over;
                body.yRot += -0.35F * back + 0.35F * over;
                leftArm.x -= 5.5F * Math.max(back, over);
                leftArm.z += 1.5F * back - 7 * over;
                rightArm.xRot += 0.7F * back;
            }
            case "roll" -> roll(t, strike, action.ends(), action.length());
            case "quake" -> quake(t, strike, action.length());
            case "whirl" -> {
                // Once around for every blow, with the axe held out.
                float out = Math.min(ease(t / 10), 1 - ease((t - action.ends() - 6) / 10));
                for (int blow : action.strikes()) root().yRot -= Mth.TWO_PI * ease((t - blow + 6) / 12);
                root().yRot += 0.5F * Math.min(ease(t / 10), 1 - ease((t - strike + 6) / 6));
                body.xRot += 0.2F * out;
                rightArm.xRot = Mth.lerp(out, rightArm.xRot, -1.2F);
                rightArm.zRot = Mth.lerp(out, rightArm.zRot, 1.1F);
                leftArm.xRot = Mth.lerp(out, leftArm.xRot, 0.3F);
                leftArm.zRot = Mth.lerp(out, leftArm.zRot, -0.9F);
            }
            case "plant" -> {
                float up = Math.min(ease(t / 12), 1 - ease((t - strike + 4) / 4));
                float down = Math.min(ease((t - strike + 4) / 4), 1 - ease((t - action.length() + 10) / 10));
                body.xRot += 0.5F * down - 0.2F * up;
                head.xRot -= 0.5F * up;
                for (ModelPart arm : new ModelPart[] {rightArm, leftArm}) arm.xRot = Mth.lerp(Math.max(up, down), arm.xRot, -2.9F * up - 0.9F * down);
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

    /** Up over its head with both hands, held there, and down in front of it. */
    private void hew(float t, float strike, float length) {
        float up = Math.min(ease(t / (strike * 0.45F)), 1 - ease((t - strike + 3) / 3));
        float down = Math.min(ease((t - strike + 3) / 3), 1 - ease((t - length + 12) / 12));
        float both = Math.max(up, down);
        body.xRot += 0.65F * down - 0.3F * up;
        head.xRot += 0.2F * up - 0.35F * down;
        rightArm.xRot = Mth.lerp(both, rightArm.xRot, -2.75F * up - 0.75F * down);
        leftArm.xRot = Mth.lerp(both, leftArm.xRot, -2.75F * up - 0.75F * down);
        rightArm.zRot = Mth.lerp(both, rightArm.zRot, -0.35F);
        leftArm.zRot = Mth.lerp(both, leftArm.zRot, 0.35F);
        rightArm.yRot = Mth.lerp(both, rightArm.yRot, 0);
        leftArm.yRot = Mth.lerp(both, leftArm.yRot, 0);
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

    /** Curls up behind its shell, turns over and over from the blow on, and comes out of it on its feet. */
    private void roll(float t, float strike, float ends, float length) {
        float curled = Math.min(ease((t - 4) / (strike - 8)), 1 - ease((t - ends - 1) / 7));
        head.xRot += 1.1F * curled;
        body.xRot += 0.75F * curled;
        for (ModelPart arm : new ModelPart[] {rightArm, leftArm}) arm.xRot = Mth.lerp(curled, arm.xRot, -1.5F);
        rightArm.zRot = Mth.lerp(curled, rightArm.zRot, -0.5F);
        leftArm.zRot = Mth.lerp(curled, leftArm.zRot, 0.5F);
        for (ModelPart thigh : thighs) thigh.xRot = Mth.lerp(curled, thigh.xRot, -2.1F);
        for (ModelPart shin : shins) shin.xRot = Mth.lerp(curled, shin.xRot, 2.2F);
        // Around its own middle, which lies this far below where the model begins, and lower once it is a ball.
        float middle = TALL - 9 + 2 * curled;
        float turned = 0;
        // It rocks back once before it goes.
        if (t < strike) turned = -0.35F * Mth.sin(Mth.clamp((t - strike + 10) / 10, 0, 1) * Mth.PI);
        else turned = (Math.min(t, ends) - strike) / (ends - strike) * Mth.TWO_PI * 3;
        trunk.xRot += turned;
        trunk.y += 2.5F * curled + middle * (1 - Mth.cos(turned));
        trunk.z -= middle * Mth.sin(turned);
    }

    /** Both fists up over its head, its weight back; then down into the floor before it, where they are stuck for a while. */
    private void quake(float t, float strike, float length) {
        float up = Math.min(ease(t / (strike * 0.6F)), 1 - ease((t - strike + 4) / 4));
        float down = Math.min(ease((t - strike + 4) / 4), 1 - ease((t - length + 18) / 16));
        body.xRot += 0.75F * down - 0.28F * up;
        head.xRot += 0.15F * up - 0.5F * down;
        for (ModelPart arm : new ModelPart[] {rightArm, leftArm}) {
            arm.xRot = Mth.lerp(Math.max(up, down), arm.xRot, -2.85F * up - 1.25F * down);
            arm.zRot = 0;
        }
        rightElbow.xRot -= 0.7F * up;
        leftElbow.xRot -= 0.7F * up;
        trunk.y += 2.4F * down;
        for (ModelPart thigh : thighs) thigh.xRot -= 0.75F * down;
        for (ModelPart shin : shins) shin.xRot += 1.1F * down;
        // Its shield goes with the arm.
        leftArm.x += 5.5F * Math.max(up, down);
        leftArm.z += 3 * Math.max(up, down);
        leftArm.y += 1.5F * Math.max(up, down);
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
