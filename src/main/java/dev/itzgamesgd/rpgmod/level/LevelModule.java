package dev.itzgamesgd.rpgmod.level;

import dev.itzgamesgd.rpgmod.core.GrowthLookup;
import dev.itzgamesgd.rpgmod.core.RegionLevelLookup;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import dev.itzgamesgd.rpgmod.level.growth.PlayerGrowth;
import dev.itzgamesgd.rpgmod.level.hunting.Hunting;

/** The level each region imposes on mobs, rewards and recommended gear (DESIGN §3), the players' own levels, and what hunting gives. */
public final class LevelModule implements RpgModule {
    @Override
    public String id() {
        return "level";
    }

    @Override
    public void initialize(RpgServices services) {
        services.register(RegionLevelLookup.class, new RegionLevels(services));
        services.register(GrowthLookup.class, PlayerGrowth.install());
        Hunting.install();
    }
}
