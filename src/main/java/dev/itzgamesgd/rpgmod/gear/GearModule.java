package dev.itzgamesgd.rpgmod.gear;

import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;

/** Phase 0 placeholder. Gear: smithing breakthroughs that use regional boss materials. */
public final class GearModule implements RpgModule {
    @Override
    public String id() {
        return "gear";
    }

    @Override
    public void initialize(RpgServices services) {
        // Nothing yet: the gear system is built in a later phase.
    }
}
