package dev.itzgamesgd.rpgmod.client.combat.boss;

import dev.itzgamesgd.rpgmod.combat.boss.BossAction;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/** What a boss is doing, and for how many ticks. */
public final class BossRenderState extends HumanoidRenderState {
    BossAction action = BossAction.NONE;
    float actionTicks;
}
