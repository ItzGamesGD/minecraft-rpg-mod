package dev.itzgamesgd.rpgmod.combat;

import dev.itzgamesgd.rpgmod.combat.e1.E1Runtime;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;

/** Combat: classes, skill trees, elite camps and field bosses. For now it runs experiment E1 (decision 0009). */
public final class CombatModule implements RpgModule {
    @Override
    public String id() {
        return "combat";
    }

    @Override
    public void initialize(RpgServices services) {
        E1Runtime.install(services);
    }
}
