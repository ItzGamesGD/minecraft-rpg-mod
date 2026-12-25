package dev.itzgamesgd.rpgmod.client.combat.boss;

import dev.itzgamesgd.rpgmod.combat.boss.BossAction;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/** What a boss is doing, and for how many ticks. */
public final class BossRenderState extends HumanoidRenderState {
    BossAction action = BossAction.NONE;
    float actionTicks;
    /** What has grown out of it, or empty. */
    final BlockModelRenderState grown = new BlockModelRenderState();
    boolean changed;
}
