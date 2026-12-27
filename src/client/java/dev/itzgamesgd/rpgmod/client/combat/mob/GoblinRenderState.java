package dev.itzgamesgd.rpgmod.client.combat.mob;

import dev.itzgamesgd.rpgmod.combat.fight.Action;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.AnimationState;

/** What drawing one goblin needs to know about it. */
public final class GoblinRenderState extends LivingEntityRenderState {
    final AnimationState swinging = new AnimationState();
    final AnimationState hopping = new AnimationState();
    float swingSpeed = 1;
    boolean staggered;
    boolean broken;
    /** What it does instead of its usual blow, and for how many ticks. */
    Action action = Action.NONE;
    float actionTicks;
}
