package dev.itzgamesgd.rpgmod.waypoint;

import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;

/** Phase 0 placeholder. Waypoints (resonance-tower style) that the player activates and travels between. */
public final class WaypointModule implements RpgModule {
    @Override
    public String id() {
        return "waypoint";
    }

    @Override
    public void initialize(RpgServices services) {
        // Nothing yet: the waypoint system is built in a later phase.
    }
}
