package dev.itzgamesgd.rpgmod.core;

/**
 * One feature package (zone, level, waypoint, npc, quest, combat, gear) exposes exactly one module.
 *
 * <p>A module publishes what other features may use by registering a core interface in {@link RpgServices},
 * and reaches other features only by looking such interfaces up. It never imports another feature package
 * (checked by the {@code validatePackageBoundaries} Gradle task, decision 0003).
 */
public interface RpgModule {
    /** Short id, equal to the feature package name (for example {@code "zone"}). */
    String id();

    /** Called once at common initialization, in the order the modules are listed. */
    void initialize(RpgServices services);
}
