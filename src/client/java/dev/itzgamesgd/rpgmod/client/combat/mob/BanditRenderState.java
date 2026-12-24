package dev.itzgamesgd.rpgmod.client.combat.mob;

import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.AnimationState;

/** How far a bandit is in his swing. */
public final class BanditRenderState extends HumanoidRenderState {
    final AnimationState swinging = new AnimationState();
    int strikeTicks;
    boolean staggered;
}
