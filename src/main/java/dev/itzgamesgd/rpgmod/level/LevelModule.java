package dev.itzgamesgd.rpgmod.level;

import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;

/** Phase 0 placeholder. Region level: the level each zone imposes on mobs, rewards and recommended gear. */
public final class LevelModule implements RpgModule {
    @Override
    public String id() {
        return "level";
    }

    @Override
    public void initialize(RpgServices services) {
        // Nothing yet: the level system is built in a later phase.
    }
}
