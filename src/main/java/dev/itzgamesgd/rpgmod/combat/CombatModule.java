package dev.itzgamesgd.rpgmod.combat;

import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;

/** Phase 0 placeholder. Combat: classes, skill trees, elite camps and field bosses. */
public final class CombatModule implements RpgModule {
    @Override
    public String id() {
        return "combat";
    }

    @Override
    public void initialize(RpgServices services) {
        // Nothing yet: the combat system is built in a later phase.
    }
}
