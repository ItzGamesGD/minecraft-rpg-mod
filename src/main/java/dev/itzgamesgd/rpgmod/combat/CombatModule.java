package dev.itzgamesgd.rpgmod.combat;

import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;

/** Combat: classes, skill trees, elite camps and field bosses. For now, the start flow: picking a class (decision 0017). */
public final class CombatModule implements RpgModule {
    @Override
    public String id() {
        return "combat";
    }

    @Override
    public void initialize(RpgServices services) {
        ClassSelection.install(services);
    }
}
