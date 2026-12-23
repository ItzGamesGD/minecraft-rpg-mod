package dev.itzgamesgd.rpgmod.gear;

import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import dev.itzgamesgd.rpgmod.gear.smithing.Smithing;
import dev.itzgamesgd.rpgmod.gear.smithing.SmithingCommands;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/** Gear: the class weapon and how it grows. Smithing for now; enchanting and breakthrough come later (decision 0020). */
public final class GearModule implements RpgModule {
    private static final int SHOW_EVERY_TICKS = 20;
    private static volatile Smithing smithing;

    @Override
    public String id() {
        return "gear";
    }

    @Override
    public void initialize(RpgServices services) {
        Smithing rules = new Smithing();
        smithing = rules;
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> SmithingCommands.register(dispatcher, rules));
        // A weapon taken from a chest, handed over or copied shows its holder's level within a second.
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % SHOW_EVERY_TICKS == 0) server.getPlayerList().getPlayers().forEach(rules::showOnItems);
        });
    }

    /** The installed rules, for tests. */
    public static Smithing smithing() {
        return smithing;
    }
}
