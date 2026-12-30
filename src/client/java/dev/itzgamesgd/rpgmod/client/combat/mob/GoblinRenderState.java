package dev.itzgamesgd.rpgmod.client.combat.mob;

import dev.itzgamesgd.rpgmod.client.combat.fight.Impacts;
import dev.itzgamesgd.rpgmod.combat.fight.Action;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.AnimationState;

/** What drawing one goblin or beast needs to know about it. */
public final class GoblinRenderState extends LivingEntityRenderState {
    final AnimationState swinging = new AnimationState();
    final AnimationState hopping = new AnimationState();
    float swingSpeed = 1;
    boolean staggered;
    boolean broken;
    /** How far its shield is up, from 0 to 1. */
    float raised;
    /** What it does instead of its usual blow, and for how many ticks. */
    Action action = Action.NONE;
    float actionTicks;

    void read(Goblin goblin, float partialTick) {
        swinging.copyFrom(goblin.swinging);
        swingSpeed = goblin.swingSpeed();
        staggered = goblin.staggered();
        broken = goblin.broken();
        raised = goblin.raised(partialTick);
        // Once the hop is over it must not hold back the run.
        if (goblin.hopping.isStarted() && goblin.hopping.getTimeInMillis(ageInTicks) > Goblin.HOP_TICKS * 50) goblin.hopping.stop();
        hopping.copyFrom(goblin.hopping);
        action = goblin.action();
        actionTicks = goblin.actionTicks(partialTick) - Impacts.extract(goblin, this);
    }
}
