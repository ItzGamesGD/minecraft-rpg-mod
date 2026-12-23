package dev.itzgamesgd.rpgmod.client;

import dev.itzgamesgd.rpgmod.RpgMod;
import dev.itzgamesgd.rpgmod.client.combat.ClassScreen;
import dev.itzgamesgd.rpgmod.client.combat.mob.GoblinRenderer;
import dev.itzgamesgd.rpgmod.client.gear.SmithingScreen;
import dev.itzgamesgd.rpgmod.client.npc.DialogueScreen;
import dev.itzgamesgd.rpgmod.client.ui.ClientScreens;
import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.combat.classes.ClassView;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.core.ui.ScreenType;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingView;
import dev.itzgamesgd.rpgmod.npc.DialogueView;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public final class RpgModClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientScreens.install();
        ScreenType<SmithingView> smithing = GearModule.smithingWindow().type();
        ClientScreens.register(smithing, view -> new SmithingScreen(smithing, view));
        ScreenType<ClassView> classes = ClassSelection.current().screen();
        ClientScreens.register(classes, view -> new ClassScreen(classes, view));
        ScreenType<DialogueView> dialogue = NpcModule.npcs().screen();
        ClientScreens.register(dialogue, view -> new DialogueScreen(dialogue, view));
        for (Goblin.Kind kind : Goblin.Kind.values()) {
            EntityRendererRegistry.register(Goblins.type(kind), context -> new GoblinRenderer(context, kind));
        }
        E1Keys.register();
        RpgMod.LOGGER.info("rpgmod client initialization complete.");
    }
}
