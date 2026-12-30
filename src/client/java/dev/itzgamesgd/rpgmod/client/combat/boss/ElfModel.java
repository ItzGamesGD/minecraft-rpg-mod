package dev.itzgamesgd.rpgmod.client.combat.boss;

import dev.itzgamesgd.rpgmod.client.combat.mob.MobModelFile;
import dev.itzgamesgd.rpgmod.combat.fight.Action;
import java.util.function.Function;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * How the fallen elf moves (decision 0094). It has no clips: every spell is a few poses that are eased into each other, so
 * that each of them lies right on the tick its blow falls. The staff goes through the right fist and stands up whenever the
 * forearm is level; only the wrist tips it.
 */
final class ElfModel extends EntityModel<BossRenderState> {
    /** Shoulder forward, inward and out to the side, then the elbow, all in radians. The wrist is the staff's, on the right only. */
    private record Arm(float forward, float inward, float out, float elbow) {
        Arm to(Arm other, float how) {
            return new Arm(Mth.lerp(how, forward, other.forward), Mth.lerp(how, inward, other.inward), Mth.lerp(how, out, other.out), Mth.lerp(how, elbow, other.elbow));
        }
    }

    /** Held beside it, the staff upright. */
    private static final Arm STAFF = new Arm(0.25F, 0, 0.14F, 1.35F);
    private static final Arm HANGS = new Arm(0.05F, 0, 0.12F, 0.35F);

    private final ModelPart trunk;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart hood;
    private final ModelPart cloak;
    private final ModelPart rightArm;
    private final ModelPart rightElbow;
    private final ModelPart leftArm;
    private final ModelPart leftElbow;
    private final ModelPart staff;
    private final ModelPart rightThigh;
    private final ModelPart rightShin;
    private final ModelPart leftThigh;
    private final ModelPart leftShin;
    private final ModelPart front;
    private final ModelPart back;
    private final ModelPart[] stones;

    ElfModel(MobModelFile file) {
        super(file.root());
        Function<String, ModelPart> bones = file.root().createPartLookup();
        trunk = bones.apply("root");
        body = bones.apply("body");
        head = bones.apply("head");
        hood = bones.apply("hood");
        cloak = bones.apply("cloak");
        rightArm = bones.apply("right_arm");
        rightElbow = bones.apply("right_elbow");
        leftArm = bones.apply("left_arm");
        leftElbow = bones.apply("left_elbow");
        staff = bones.apply("staff");
        rightThigh = bones.apply("right_thigh");
        rightShin = bones.apply("right_shin");
        leftThigh = bones.apply("left_thigh");
        leftShin = bones.apply("left_shin");
        front = bones.apply("skirt_front");
        back = bones.apply("skirt_back");
        stones = new ModelPart[] {bones.apply("stone_1"), bones.apply("stone_2"), bones.apply("stone_3")};
    }

    @Override
    public void setupAnim(BossRenderState state) {
        super.setupAnim(state);
        Action action = state.action;
        float t = state.actionTicks;
        boolean saved = ElfRenderer.saved(state);
        hood.visible = !saved;
        staff.visible = !saved;
        for (int i = 0; i < stones.length; i++) stones[i].visible = i < state.stones;
        head.yRot = state.yRot * Mth.DEG_TO_RAD;
        head.xRot = state.xRot * Mth.DEG_TO_RAD;
        float breath = Mth.sin(state.ageInTicks * 0.08F);
        walk(state.walkAnimationPos, state.walkAnimationSpeed);
        cloak.xRot = 0.06F + 0.5F * Math.min(0.8F, state.walkAnimationSpeed) + 0.02F * breath;
        Arm right = STAFF;
        Arm left = HANGS;
        float wrist = 0;
        if (action.none() || t < 0) {
            body.xRot += 0.02F * breath;
            set(right, left, wrist);
            return;
        }
        float over = 1 - ease((t - action.ends() - 6) / Math.max(1, action.length() - action.ends() - 6));
        switch (action.animation()) {
            case "volley" -> {
                // The staff goes back past its ear, and is driven ahead for every one, with the whole side behind it.
                float back = 0;
                float out = 0;
                for (int blow : action.strikes()) {
                    back = Math.max(back, Math.min(ease((t - blow + 13) / 8), 1 - ease((t - blow + 3) / 3)));
                    out = Math.max(out, Math.min(ease((t - blow + 3) / 3), 1 - ease((t - blow - 3) / 5)));
                }
                right = right.to(new Arm(0.9F, -0.1F, 0.55F, 1.9F), back).to(new Arm(1.5F, 0.2F, 0, 0.12F), out);
                wrist = 0.35F * back + 1.05F * out;
                left = left.to(new Arm(1.35F, 0.1F, 0.1F, 0.25F), back).to(new Arm(0.4F, 0, 0.4F, 1.5F), out);
                body.yRot = 0.55F * back - 0.45F * out;
                body.xRot = -0.08F * back + 0.2F * out;
                head.yRot -= body.yRot;
                step(0.35F * back + 0.55F * out);
            }
            case "summon" -> {
                // Both hands high up beside its face, and all of its weight down with them for every one.
                float up = 0;
                float down = 0;
                for (int blow : action.strikes()) {
                    up = Math.max(up, Math.min(ease((t - blow + 15) / 10), 1 - ease((t - blow + 3) / 3)));
                    down = Math.max(down, Math.min(ease((t - blow + 3) / 3), 1 - ease((t - blow - 3) / 6)));
                }
                right = right.to(new Arm(2.7F, 0, 0.28F, 0.35F), up).to(new Arm(0.75F, 0.35F, 0, 0.8F), down);
                left = left.to(new Arm(2.7F, 0, 0.4F, 0.35F), up).to(new Arm(0.75F, 0.35F, 0, 0.8F), down);
                wrist = 1.5F * up;
                body.xRot = -0.18F * up + 0.24F * down;
                head.xRot += -0.25F * up + 0.1F * down;
                crouch(0.32F * down);
            }
            case "lash" -> {
                // From its right to its left and back again, low over the floor; its hips go first.
                float side = 0;
                float low = 0;
                for (int i = 0; i < action.strikes().size(); i++) {
                    float blow = action.strikes().get(i);
                    float to = i % 2 == 0 ? 1 : -1;
                    float draws = Math.min(ease((t - blow + 16) / 10), 1 - ease((t - blow + 4) / 5));
                    float swings = Math.min(ease((t - blow + 4) / 5), i == action.strikes().size() - 1 ? over : 1 - ease((t - blow - 6) / 6));
                    side += to * (swings - draws);
                    low = Math.max(low, Math.max(draws, swings));
                }
                right = right.to(new Arm(0.95F, 0.75F * side, 0.2F, 0.25F), low);
                wrist = 1.0F * low;
                left = left.to(new Arm(0.7F, 0.3F, 0.55F + 0.3F * side, 0.7F), low);
                body.yRot = -0.75F * side;
                body.xRot = 0.22F * low;
                head.yRot -= body.yRot;
                crouch(0.4F * low);
            }
            case "fade" -> {
                // It draws everything in, and lets go of it to all sides.
                float in = Math.min(ease(t / 14), 1 - ease((t - action.strikes().getFirst() + 2) / 3));
                float out = Math.min(ease((t - action.strikes().getFirst() + 2) / 3), 1 - ease((t - action.strikes().getFirst() - 8) / 10));
                right = right.to(new Arm(0.9F, 0.75F, 0, 1.9F), in).to(new Arm(0.4F, -0.2F, 1.35F, 0.2F), out);
                left = left.to(new Arm(0.9F, 0.75F, 0, 1.9F), in).to(new Arm(0.4F, -0.2F, 1.35F, 0.2F), out);
                body.xRot = 0.42F * in - 0.22F * out;
                head.xRot += 0.3F * in - 0.35F * out;
                cloak.xRot += 0.9F * out;
                crouch(0.55F * in);
            }
            case Action.ROAR -> {
                // The stone has just been torn out of it: it reels, a hand where that was.
                float how = Mth.sin(Mth.clamp(t / action.length(), 0, 1) * Mth.PI);
                body.xRot = -0.45F * how;
                body.zRot = 0.1F * Mth.sin(t * 0.6F) * how;
                head.xRot = -0.5F * how;
                left = left.to(new Arm(1.0F, 0.9F, 0, 2.0F), how);
                right = right.to(new Arm(0.1F, 0, 0.9F, 0.6F), how);
                rightThigh.xRot = 0.45F * how;
                rightShin.xRot = 0.3F * how;
                leftThigh.xRot = -0.2F * how;
            }
            case Action.GROGGY -> {
                // Down on its knees, holding on to the staff. What is to be broken next stands out.
                float how = Mth.clamp(Math.min(t / 5, (action.length() - t) / 6), 0, 1);
                kneel(how);
                body.xRot = 0.38F * how + 0.03F * breath;
                head.xRot = 0.35F * how;
                head.yRot = 0;
                right = right.to(new Arm(1.15F, 0.1F, 0, 0.45F), how);
                left = left.to(new Arm(0.25F, 0, 0.35F, 0.25F), how);
                if (state.stones > 0) {
                    ModelPart bare = stones[state.stones - 1];
                    bare.xScale = bare.yScale = bare.zScale = 1 + how * (0.25F + 0.18F * Mth.sin(state.ageInTicks * 0.5F));
                }
            }
            case Action.SAVED -> {
                // It sinks down, both hands on the ground. Then it breathes, and slowly lifts its head.
                float how = ease(t / 16);
                float lifts = ease((t - 50) / 40);
                kneel(how);
                body.xRot = Mth.lerp(lifts, 0.75F * how, 0.16F) + 0.03F * breath;
                head.xRot = Mth.lerp(lifts, 0.6F * how, -0.05F);
                head.yRot = 0;
                Arm ground = new Arm(0.75F, 0.1F, 0.05F, 0.1F);
                Arm lap = new Arm(0.45F, 0.35F, 0, 0.75F);
                right = new Arm(0.2F, 0, 0.3F, 0.4F).to(ground, how).to(lap, lifts);
                left = HANGS.to(ground, how).to(lap, lifts);
            }
            default -> {
            }
        }
        set(right, left, wrist);
    }

    private void set(Arm right, Arm left, float wrist) {
        rightArm.xRot = -right.forward - body.xRot * 0.5F;
        rightArm.yRot = -right.inward;
        rightArm.zRot = right.out;
        rightElbow.xRot = -right.elbow;
        leftArm.xRot = -left.forward - body.xRot * 0.5F;
        leftArm.yRot = left.inward;
        leftArm.zRot = -left.out;
        leftElbow.xRot = -left.elbow;
        staff.xRot = wrist;
    }

    private void walk(float pos, float speed) {
        float swing = Mth.cos(pos * 0.7F) * 0.75F * Math.min(1, speed);
        rightThigh.xRot = swing;
        leftThigh.xRot = -swing;
        rightShin.xRot = Math.max(0, swing) * 0.9F;
        leftShin.xRot = Math.max(0, -swing) * 0.9F;
        front.xRot = -Math.abs(swing) * 0.7F;
        back.xRot = Math.abs(swing) * 0.7F;
    }

    /** The left foot goes ahead and takes the weight. */
    private void step(float how) {
        leftThigh.xRot = -0.75F * how;
        leftShin.xRot = 0.55F * how;
        rightThigh.xRot = 0.5F * how;
        rightShin.xRot = 0.15F * how;
        front.xRot = -0.7F * how;
        back.xRot = 0.45F * how;
        trunk.y += 1.3F * how;
    }

    private void crouch(float how) {
        for (ModelPart thigh : new ModelPart[] {rightThigh, leftThigh}) thigh.xRot = -1.1F * how;
        for (ModelPart shin : new ModelPart[] {rightShin, leftShin}) shin.xRot = 1.9F * how;
        front.xRot = -1.0F * how;
        trunk.y += 4.5F * how * how + 1.2F * how;
    }

    private void kneel(float how) {
        for (ModelPart thigh : new ModelPart[] {rightThigh, leftThigh}) thigh.xRot = Mth.lerp(how, thigh.xRot, -0.25F);
        for (ModelPart shin : new ModelPart[] {rightShin, leftShin}) shin.xRot = Mth.lerp(how, shin.xRot, 1.75F);
        front.xRot = Mth.lerp(how, front.xRot, -0.35F);
        back.xRot = Mth.lerp(how, back.xRot, 0.5F);
        cloak.xRot = Mth.lerp(how, cloak.xRot, 0.35F);
        trunk.y += 5.2F * how;
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
