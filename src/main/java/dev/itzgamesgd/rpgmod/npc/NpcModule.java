package dev.itzgamesgd.rpgmod.npc;

import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;

/** Phase 0 placeholder. NPCs placed in villages and the hub, and their dialogue hooks. */
public final class NpcModule implements RpgModule {
    @Override
    public String id() {
        return "npc";
    }

    @Override
    public void initialize(RpgServices services) {
        // Nothing yet: the npc system is built in a later phase.
    }
}
