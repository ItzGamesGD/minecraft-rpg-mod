package dev.itzgamesgd.rpgmod.gear;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import dev.itzgamesgd.rpgmod.core.WeaponLookup;
import dev.itzgamesgd.rpgmod.core.interact.Interactions;
import dev.itzgamesgd.rpgmod.gear.bound.BoundItems;
import dev.itzgamesgd.rpgmod.gear.smithing.Smithing;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingCommands;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingWindow;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/** Gear: the class weapon and how it grows. Smithing and the weapon staying with its owner; enchanting and breakthrough come later (decision 0020). */
public final class GearModule implements RpgModule {
    private static final int SHOW_EVERY_TICKS = 20;
    private static volatile Smithing smithing;
    private static volatile SmithingWindow window;

    @Override
    public String id() {
        return "gear";
    }

    @Override
    public void initialize(RpgServices services) {
        Smithing rules = new Smithing();
        SmithingWindow opened = new SmithingWindow(rules);
        smithing = rules;
        services.register(WeaponLookup.class, rules);
        BoundItems.install();
        Interactions.register(RpgIds.id("smithing"), opened::openFromTalk);
        window = opened;
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> SmithingCommands.register(dispatcher, rules, opened));
        // A weapon taken from a chest, handed over or copied shows its holder's level within a second.
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % SHOW_EVERY_TICKS == 0) server.getPlayerList().getPlayers().forEach(rules::showOnItems);
        });
    }

    /** The installed rules, for tests. */
    public static Smithing smithing() {
        return smithing;
    }

    /** The smithing window, for whoever opens it and for the client that draws it. */
    public static SmithingWindow smithingWindow() {
        return window;
    }
}
