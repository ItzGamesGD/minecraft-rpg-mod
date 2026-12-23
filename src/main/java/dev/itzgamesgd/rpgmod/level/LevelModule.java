package dev.itzgamesgd.rpgmod.level;

import dev.itzgamesgd.rpgmod.core.RegionLevelLookup;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import dev.itzgamesgd.rpgmod.level.hunting.Hunting;

/** Region level: the level each region imposes on mobs, rewards and recommended gear (DESIGN §3), and what hunting gives. */
public final class LevelModule implements RpgModule {
    @Override
    public String id() {
        return "level";
    }

    @Override
    public void initialize(RpgServices services) {
        services.register(RegionLevelLookup.class, new RegionLevels(services));
        Hunting.install();
    }
}
