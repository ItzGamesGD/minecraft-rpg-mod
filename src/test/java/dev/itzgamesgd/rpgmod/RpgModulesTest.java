package dev.itzgamesgd.rpgmod;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.itzgamesgd.rpgmod.core.RpgModule;
import java.util.List;
import org.junit.jupiter.api.Test;

class RpgModulesTest {
    @Test
    void everyFeaturePackageHasOneModuleNamedAfterIt() {
        List<RpgModule> modules = RpgModules.all();
        List<String> ids = modules.stream().map(RpgModule::id).toList();
        assertEquals(List.of("zone", "level", "waypoint", "npc", "quest", "combat", "gear"), ids);
        for (RpgModule module : modules) {
            assertEquals("dev.itzgamesgd.rpgmod." + module.id(), module.getClass().getPackageName(),
                    module.getClass().getName() + " must live in the package named by its id");
        }
    }
}
