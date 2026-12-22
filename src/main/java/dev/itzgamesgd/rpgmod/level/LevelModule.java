package dev.itzgamesgd.rpgmod.level;

import dev.itzgamesgd.rpgmod.core.RegionLevelLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import org.slf4j.LoggerFactory;

/** Region level: the level each region imposes on mobs, rewards and recommended gear (DESIGN §3). */
public final class LevelModule implements RpgModule {
    @Override
    public String id() {
        return "level";
    }

    @Override
    public void initialize(RpgServices services) {
        RegionLevels levels = new RegionLevels(services, LoggerFactory.getLogger(RpgIds.MOD_ID + "/level"));
        services.register(RegionLevelLookup.class, levels);
        ServerLifecycleEvents.SERVER_STARTED.register(server -> levels.reload(server.getResourceManager()));
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            if (success) levels.reload(server.getResourceManager());
        });
    }
}
