package dev.itzgamesgd.rpgmod;

import dev.itzgamesgd.rpgmod.combat.CombatModule;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.gear.GearModule;
import dev.itzgamesgd.rpgmod.level.LevelModule;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.waypoint.WaypointModule;
import dev.itzgamesgd.rpgmod.zone.ZoneModule;
import java.util.List;

/** Every feature module, in initialization order. Adding a feature means adding one line here. */
public final class RpgModules {
    private RpgModules() {
    }

    public static List<RpgModule> all() {
        return List.of(
                new ZoneModule(),
                new LevelModule(),
                new WaypointModule(),
                new NpcModule(),
                new QuestModule(),
                new CombatModule(),
                new GearModule());
    }
}
