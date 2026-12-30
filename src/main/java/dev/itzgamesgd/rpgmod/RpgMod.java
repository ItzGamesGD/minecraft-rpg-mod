package dev.itzgamesgd.rpgmod;

import dev.itzgamesgd.rpgmod.core.GrowthParticles;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.event.KillCredits;
import dev.itzgamesgd.rpgmod.core.interact.Undergrowth;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import dev.itzgamesgd.rpgmod.core.item.Keepsakes;
import dev.itzgamesgd.rpgmod.core.item.Materials;
import dev.itzgamesgd.rpgmod.core.item.Supplies;
import dev.itzgamesgd.rpgmod.core.profile.UnlockCommands;
import dev.itzgamesgd.rpgmod.core.sound.RpgSounds;
import dev.itzgamesgd.rpgmod.core.sound.Soundtrack;
import dev.itzgamesgd.rpgmod.core.ui.RpgHuds;
import dev.itzgamesgd.rpgmod.core.ui.RpgScreens;
import dev.itzgamesgd.rpgmod.core.vfx.GrowthVfx;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class RpgMod implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger(RpgIds.MOD_ID);

    private static final RpgServices SERVICES = new RpgServices();
    private static final List<String> INITIALIZED = new ArrayList<>();

    @Override
    public void onInitialize() {
        RpgSounds.install();
        Soundtrack.install();
        GrowthParticles.install();
        GrowthVfx.install();
        DataFolders.install();
        Currencies.install();
        Materials.install();
        Supplies.install();
        Keepsakes.install();
        KillCredits.install();
        Undergrowth.install();
        UnlockCommands.install();
        RpgScreens.install();
        RpgHuds.install();
        for (RpgModule module : RpgModules.all()) {
            module.initialize(SERVICES);
            INITIALIZED.add(module.id());
            LOGGER.info("rpgmod module ready: {}", module.id());
        }
        LOGGER.info("rpgmod common initialization complete.");
    }

    public static RpgServices services() {
        return SERVICES;
    }

    public static List<String> initializedModuleIds() {
        return Collections.unmodifiableList(INITIALIZED);
    }
}
