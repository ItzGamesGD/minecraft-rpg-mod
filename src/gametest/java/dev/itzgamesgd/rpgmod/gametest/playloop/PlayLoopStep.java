package dev.itzgamesgd.rpgmod.gametest.playloop;

/**
 * One step of the play loop capture (decision 0010). A step drives the real client through {@link PlayLoop}, takes
 * screenshots with {@link PlayLoop#shot(String)} and throws {@link AssertionError} when something it needs did not
 * happen. It never judges whether the game is fun; a person does that from the screenshots.
 */
public interface PlayLoopStep {
    /** Short lowercase id used in screenshot names, the log and the {@code rpgmod.playloop.steps} filter. */
    String id();

    /** One line saying what the step does, printed in the log and the index. */
    String description();

    void run(PlayLoop loop);
}
