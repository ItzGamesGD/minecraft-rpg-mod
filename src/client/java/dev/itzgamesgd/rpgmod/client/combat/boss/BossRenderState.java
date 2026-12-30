package dev.itzgamesgd.rpgmod.client.combat.boss;

import dev.itzgamesgd.rpgmod.combat.fight.Action;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/** What a boss is doing, and for how many ticks. */
public final class BossRenderState extends HumanoidRenderState {
    Action action = Action.NONE;
    float actionTicks;
    /** What has grown out of it, or empty. */
    final BlockModelRenderState grown = new BlockModelRenderState();
    boolean changed;
    /** How many stones are left in its body. */
    int stones;
}
