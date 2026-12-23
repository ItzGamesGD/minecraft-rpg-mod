package dev.itzgamesgd.rpgmod.client;

import dev.itzgamesgd.rpgmod.RpgMod;
import dev.itzgamesgd.rpgmod.client.combat.ClassScreen;
import dev.itzgamesgd.rpgmod.client.gear.SmithingScreen;
import dev.itzgamesgd.rpgmod.client.ui.ClientScreens;
import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.combat.classes.ClassView;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import net.fabricmc.api.ClientModInitializer;

public final class RpgModClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientScreens.install();
        ScreenType<SmithingView> smithing = GearModule.smithingWindow().type();
        ClientScreens.register(smithing, view -> new SmithingScreen(smithing, view));
        ScreenType<ClassView> classes = ClassSelection.current().screen();
        ClientScreens.register(classes, view -> new ClassScreen(classes, view));
        RpgMod.LOGGER.info("rpgmod client initialization complete.");
    }
}
