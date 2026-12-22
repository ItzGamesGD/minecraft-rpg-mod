package dev.itzgamesgd.rpgmod.client;

import dev.itzgamesgd.rpgmod.RpgMod;
import net.fabricmc.api.ClientModInitializer;

public final class RpgModClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        E1Keys.register();
        RpgMod.LOGGER.info("rpgmod client initialization complete.");
    }
}
