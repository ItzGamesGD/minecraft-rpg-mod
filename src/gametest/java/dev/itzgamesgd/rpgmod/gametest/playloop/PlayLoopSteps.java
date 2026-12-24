package dev.itzgamesgd.rpgmod.gametest.playloop;

import java.util.List;

/**
 * The play loop in order. To add a step for an experiment, write one {@link PlayLoopStep} class and add one line here
 * where it belongs in the loop. Steps run in this order; the loop ends by leaving the world after the last one.
 */
public final class PlayLoopSteps {
    private PlayLoopSteps() {
    }

    public static List<PlayLoopStep> all() {
        return List.of(
                new ClassStep(),
                new GoblinStep(),
                new MovesStep(),
                new LapStep(),
                new SmithStep(),
                new SmithNpcStep(),
                new KeepStep(),
                new JoinWorldStep(),
                new WalkStep(),
                new LookAroundStep(),
                new InventoryStep());
    }
}
