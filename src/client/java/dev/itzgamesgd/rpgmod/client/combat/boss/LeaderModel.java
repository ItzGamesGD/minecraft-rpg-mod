package dev.itzgamesgd.rpgmod.client.combat.boss;

import dev.itzgamesgd.rpgmod.client.combat.mob.DrawnMove;
import dev.itzgamesgd.rpgmod.client.combat.mob.MobModelFile;
import dev.itzgamesgd.rpgmod.combat.fight.Action;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.animation.KeyframeAnimation;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** The goblin leader (decisions 0058 and 0113): its file's run, sweep and smash; its charge, roar and kneeling are drawn here. */
final class LeaderModel extends EntityModel<BossRenderState> {
    private final ModelPart trunk;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightThigh;
    private final ModelPart rightShin;
    private final ModelPart leftThigh;
    private final ModelPart leftShin;
    private final KeyframeAnimation run;
    private final Map<String, DrawnMove> moves;

    LeaderModel(MobModelFile file) {
        super(file.root());
        Function<String, ModelPart> bones = file.root().createPartLookup();
        trunk = bones.apply("root");
        body = bones.apply("body");
        head = bones.apply("head");
        rightArm = bones.apply("right_arm");
        leftArm = bones.apply("left_arm");
        rightThigh = bones.apply("right_thigh");
        rightShin = bones.apply("right_shin");
        leftThigh = bones.apply("left_thigh");
        leftShin = bones.apply("left_shin");
        run = file.animations().get("run").bake(file.root());
        moves = DrawnMove.of(file, file.root());
    }

    @Override
    public void setupAnim(BossRenderState state) {
        super.setupAnim(state);
        head.yRot += state.yRot * Mth.DEG_TO_RAD;
        head.xRot += state.xRot * Mth.DEG_TO_RAD;
        float breath = Mth.sin(state.ageInTicks * 0.09F);
        body.xRot += 0.03F * breath;
        head.xRot -= 0.03F * breath;
        run.applyWalk(state.walkAnimationPos, state.walkAnimationSpeed, 1.1F, 2.2F);
        Action action = state.action;
        float t = state.actionTicks;
        if (action.none() || t < 0) return;
        switch (action.animation()) {
            case "charge" -> charge(action, t);
            case Action.ROAR -> roar(Mth.sin(Mth.clamp(t / action.length(), 0, 1) * Mth.PI), state.ageInTicks);
            case Action.GROGGY -> kneel(Mth.clamp(Math.min(t, action.length() - t) / 5, 0, 1), state.ageInTicks);
            default -> moves.getOrDefault(action.animation(), moves.get("sweep")).apply(action, t);
        }
    }

    /** It hops back, scrapes the ground with one foot, runs with its head down and stumbles once it is through. */
    private void charge(Action action, float t) {
        float start = action.strikes().getFirst();
        float down = Reach.ease((t - 11) / 8);
        float runs = Reach.ease((t - start + 2) / 3);
        float over = Reach.ease((t - action.ends()) / 4);
        float up = Reach.ease((t - action.length() + 14) / 12);
        float scrapes = t > 15 && t < start - 2 ? 1 : 0;
        float scrape = Math.max(0, Mth.sin((t - 15) * 0.62F)) * scrapes;
        float bend = (0.45F * down + 0.35F * runs + 0.35F * over) * (1 - up);
        body.xRot += bend;
        body.zRot += 0.16F * over * (1 - up) * Mth.sin(t * 0.7F);
        head.xRot -= 0.35F * down * (1 - over);
        head.xRot += 0.5F * over * (1 - up);
        trunk.y += 1.6F * down * (1 - up);
        rightArm.xRot = Mth.lerp(down * (1 - up), rightArm.xRot, 0.9F - 1.3F * over);
        leftArm.xRot = Mth.lerp(down * (1 - up), leftArm.xRot, 0.9F - 1.5F * over);
        rightArm.zRot += 0.35F * down * (1 - up);
        leftArm.zRot -= 0.35F * down * (1 - up);
        rightThigh.xRot += scrape * 0.9F - 0.35F * scrapes;
        rightShin.xRot += scrape * 0.5F;
    }

    private void roar(float how, float age) {
        head.xRot = -0.6F * how + 0.05F * Mth.sin(age * 2) * how;
        rightArm.xRot = -0.5F * how;
        leftArm.xRot = -0.5F * how;
        rightArm.zRot = 1.2F * how;
        leftArm.zRot = -1.2F * how;
    }

    private void kneel(float how, float age) {
        trunk.y += 3.5F * how;
        body.xRot = 0.5F * how;
        head.xRot = (0.55F + 0.08F * Mth.sin(age * 0.2F)) * how;
        head.yRot = 0;
        rightArm.xRot = -0.6F * how;
        leftArm.xRot = -0.3F * how;
        rightThigh.xRot = -1.4F * how;
        rightShin.xRot = 1.4F * how;
        leftThigh.xRot = 0.2F * how;
        leftShin.xRot = 1.3F * how;
    }
}
