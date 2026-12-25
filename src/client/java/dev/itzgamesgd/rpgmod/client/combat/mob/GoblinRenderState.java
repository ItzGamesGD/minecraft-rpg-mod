package dev.itzgamesgd.rpgmod.client.combat.mob;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.AnimationState;

/** What drawing one goblin needs to know about it. */
public final class GoblinRenderState extends LivingEntityRenderState {
    final AnimationState swinging = new AnimationState();
    final AnimationState hopping = new AnimationState();
    float swingSpeed = 1;
    boolean staggered;
    boolean broken;
}
