package dev.itzgamesgd.rpgmod.client.combat.mob;

import dev.itzgamesgd.rpgmod.client.combat.fight.Stances;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** A person who raises the weapon high and brings it down when the blow falls. */
public final class BanditModel extends HumanoidModel<BanditRenderState> {
    private static final float CHOP = 3;
    private static final float BACK = 8;

    public BanditModel(ModelPart root) {
        super(root);
    }

    @Override
    public void setupAnim(BanditRenderState state) {
        super.setupAnim(state);
        if (state.staggered) {
            head.xRot = 0.5F;
            rightArm.xRot = 0;
            leftArm.xRot = 0;
            return;
        }
        if (!state.action.none() && Stances.pose(this, state.action, state.actionTicks, state.ageInTicks)) return;
        if (!state.swinging.isStarted()) return;
        float t = state.swinging.getTimeInMillis(state.ageInTicks) / 50.0F;
        float blow = state.strikeTicks - 1.5F;
        float pitch;
        if (t < blow) pitch = Mth.lerp(ease(t / blow * 1.4F), rightArm.xRot, -2.8F);
        else if (t < blow + CHOP) pitch = Mth.lerp((t - blow) / CHOP, -2.8F, -0.4F);
        else if (t < blow + CHOP + BACK) pitch = Mth.lerp((t - blow - CHOP) / BACK, -0.4F, rightArm.xRot);
        else return;
        rightArm.xRot = pitch;
        rightArm.yRot = 0;
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
