package dev.itzgamesgd.rpgmod.quest;

import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;

/** Phase 0 placeholder. Quests: main path, discovery and guild daily quests. */
public final class QuestModule implements RpgModule {
    @Override
    public String id() {
        return "quest";
    }

    @Override
    public void initialize(RpgServices services) {
        // Nothing yet: the quest system is built in a later phase.
    }
}
