package dev.itzgamesgd.rpgmod.zone;

import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;

/** Phase 0 placeholder. Zone registry: world SavedData mapping zone id to bounds, kind and tier. */
public final class ZoneModule implements RpgModule {
    @Override
    public String id() {
        return "zone";
    }

    @Override
    public void initialize(RpgServices services) {
        // Nothing yet: the zone system is built in a later phase.
    }
}
