package dev.itzgamesgd.rpgmod.client.combat.boss;

import dev.itzgamesgd.rpgmod.client.combat.fight.Stances;
import dev.itzgamesgd.rpgmod.combat.fight.Action;
import java.util.List;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** Moves a person's body through a boss's attacks. Each blow is seen when it falls, whatever ticks the data gives it. */
public final class BossModel extends HumanoidModel<BossRenderState> {
    public BossModel(ModelPart root) {
        super(root);
    }

    @Override
    public void setupAnim(BossRenderState state) {
        super.setupAnim(state);
        Action action = state.action;
        float t = state.actionTicks;
        if (action.none() || t < 0) return;
        switch (action.animation()) {
            case "smash" -> smash(action, t);
            case Action.ROAR -> roar(Mth.sin(Mth.clamp(t / action.length(), 0, 1) * Mth.PI), state.ageInTicks);
            case Action.GROGGY -> kneel(Math.min(1, Math.min(t, action.length() - t) / 5), state.ageInTicks);
            default -> {
                if (!Stances.pose(this, action, t, state.ageInTicks)) slash(Reach.slashing(action, t));
            }
        }
    }

    private void slash(Reach pose) {
        turnChest(pose.chest());
        rightArm.xRot = pose.pitch();
        rightArm.yRot = pose.yaw() + pose.chest() * 0.5F;
        rightArm.zRot = 0;
        leftArm.xRot = -0.5F;
        leftArm.zRot = -0.3F;
    }

    /** Both hands high over the head, held there, then down onto the ground. */
    private void smash(Action action, float t) {
        float blow = action.strikes().getFirst() - 2F;
        float up = Reach.ease(t / blow * 1.5F);
        float down = Mth.clamp((t - blow) / 3, 0, 1);
        float back = Reach.ease((t - blow - 12) / (action.length() - blow - 12));
        float bend = down * (1 - back) * 0.75F;
        float arms = Mth.lerp(down, up * -3.0F, -0.9F) * (1 - back);
        lean(bend - up * (1 - down) * 0.15F);
        rightArm.xRot = arms;
        leftArm.xRot = arms;
        rightArm.yRot = -0.35F * up * (1 - back);
        leftArm.yRot = 0.35F * up * (1 - back);
        rightArm.zRot = 0;
        leftArm.zRot = 0;
    }

    private void roar(float how, float age) {
        head.xRot = -0.6F * how + 0.05F * Mth.sin(age * 2) * how;
        rightArm.xRot = -0.5F * how;
        leftArm.xRot = -0.5F * how;
        rightArm.zRot = 1.2F * how;
        leftArm.zRot = -1.2F * how;
    }

    private void kneel(float how, float age) {
        how = Mth.clamp(how, 0, 1);
        root.y += 5 * how;
        lean(0.45F * how);
        head.xRot = (0.6F + 0.08F * Mth.sin(age * 0.2F)) * how;
        head.yRot = 0;
        rightArm.xRot = -0.5F * how;
        leftArm.xRot = -0.2F * how;
        rightLeg.xRot = -1.35F * how;
        rightLeg.y -= 1 * how;
        leftLeg.xRot = 0.95F * how;
    }

    /** The arms hang on the chest, but the game's model does not know it. */
    private void turnChest(float yaw) {
        body.yRot = yaw;
        rightArm.x = -Mth.cos(yaw) * 5;
        rightArm.z = Mth.sin(yaw) * 5;
        leftArm.x = Mth.cos(yaw) * 5;
        leftArm.z = -Mth.sin(yaw) * 5;
    }

    /** Bends forward from the hips. */
    private void lean(float pitch) {
        float height = 12;
        float forward = -Mth.sin(pitch) * height;
        float lower = (1 - Mth.cos(pitch)) * height;
        body.xRot = pitch;
        for (ModelPart part : List.of(body, head, rightArm, leftArm)) {
            part.z += forward;
            part.y += lower;
        }
    }
}
