package dev.itzgamesgd.rpgmod.client.combat.mob;

import dev.itzgamesgd.rpgmod.combat.fight.Action;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.AnimationState;

/** How far a bandit is in his swing. */
public final class BanditRenderState extends HumanoidRenderState {
    final AnimationState swinging = new AnimationState();
    int strikeTicks;
    boolean staggered;
    /** What it does instead of its usual blow, and for how many ticks. */
    Action action = Action.NONE;
    float actionTicks;
}
