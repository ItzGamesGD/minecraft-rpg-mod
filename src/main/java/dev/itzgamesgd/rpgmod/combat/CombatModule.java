package dev.itzgamesgd.rpgmod.combat;

import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.combat.classes.WeaponReissue;
import dev.itzgamesgd.rpgmod.combat.e1.E1Runtime;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RegionLookup;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import dev.itzgamesgd.rpgmod.core.interact.Interactions;
import java.util.Optional;

/** Combat: classes, skill trees, elite camps and field bosses. For now, the start flow: picking a class (decision 0017), and experiment E1 (decision 0009). */
public final class CombatModule implements RpgModule {
    @Override
    public String id() {
        return "combat";
    }

    @Override
    public void initialize(RpgServices services) {
        Goblins.install(services.require(RegionLookup.class), services.require(PlaceLookup.class));
        ClassSelection selection = ClassSelection.install(services);
        Interactions.register(RpgIds.id("reissue_weapon"), (player, stillThere) ->
                Optional.of(WeaponReissue.reissue(player, selection.choice())));
        E1Runtime.install(services);
    }
}
