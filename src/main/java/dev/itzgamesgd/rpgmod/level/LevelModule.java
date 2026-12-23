package dev.itzgamesgd.rpgmod.level;

import dev.itzgamesgd.rpgmod.core.RegionLevelLookup;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;

/** Region level: the level each region imposes on mobs, rewards and recommended gear (DESIGN §3). */
public final class LevelModule implements RpgModule {
    @Override
    public String id() {
        return "level";
    }

    @Override
    public void initialize(RpgServices services) {
        services.register(RegionLevelLookup.class, new RegionLevels(services));
    }
}
