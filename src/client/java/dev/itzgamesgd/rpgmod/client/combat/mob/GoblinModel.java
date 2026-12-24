package dev.itzgamesgd.rpgmod.client.combat.mob;

import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import java.util.function.Function;
import net.minecraft.client.animation.KeyframeAnimation;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** Any goblin: the bones {@code head} and {@code body}, and the animations run, attack and jump. */
public final class GoblinModel extends EntityModel<GoblinRenderState> {
    private static final float DRAWN_HOP = 23;
    private final ModelPart head;
    private final ModelPart body;
    private final KeyframeAnimation run;
    private final KeyframeAnimation attack;
    private final KeyframeAnimation hop;

    public GoblinModel(MobModelFile file) {
        super(file.root());
        Function<String, ModelPart> bones = file.root().createPartLookup();
        head = bones.apply("head");
        body = bones.apply("body");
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
        attack.apply(state.swinging, state.ageInTicks, state.swingSpeed);
        // Drawn for a longer hop than it does.
        hop.apply(state.hopping, state.ageInTicks, DRAWN_HOP / Goblin.HOP_TICKS);
        if (!state.staggered) return;
        // Bent over and swaying.
        body.xRot += 0.35F;
        body.zRot += 0.12F * Mth.sin(state.ageInTicks * 0.35F);
        head.xRot += 0.4F;
    }
}
