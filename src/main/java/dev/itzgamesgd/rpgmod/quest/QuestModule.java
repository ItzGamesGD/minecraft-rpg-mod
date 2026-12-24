package dev.itzgamesgd.rpgmod.quest;

import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;

/** Quests: main path, discovery and guild daily quests. For now only the line that says where to go (decision 0034). */
public final class QuestModule implements RpgModule {
    private static volatile Guidance guidance;

    @Override
    public String id() {
        return "quest";
    }

    @Override
    public void initialize(RpgServices services) {
        guidance = new Guidance(services.require(PlaceLookup.class));
        guidance.install();
    }

    /** The installed guidance, for the client and tests. */
    public static Guidance guidance() {
        return guidance;
    }
}
