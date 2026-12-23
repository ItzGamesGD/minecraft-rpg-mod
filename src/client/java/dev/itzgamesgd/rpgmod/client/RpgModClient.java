package dev.itzgamesgd.rpgmod.client;

import dev.itzgamesgd.rpgmod.RpgMod;
import dev.itzgamesgd.rpgmod.client.ui.ClientScreens;
import net.fabricmc.api.ClientModInitializer;

public final class RpgModClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientScreens.install();
        E1Keys.register();
        RpgMod.LOGGER.info("rpgmod client initialization complete.");
    }
}
