package dev.itzgamesgd.rpgmod.waypoint;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.rule.Condition;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

/** {@code {"type": "rpgmod:waypoint_found", "waypoint": "goblin_ground"}}: whether the player can travel there. */
record WaypointFound(Waypoints network, String waypoint) implements Condition {
    @Override
    public boolean test(ServerPlayer player) {
        return network.found(player).contains(waypoint);
    }

    @Override
    public void fulfil(ServerPlayer player) {
        network.find(player, waypoint);
    }

    @Override
    public void check(Consumer<String> problem) {
        if (!DataFolders.has("waypoints", RpgIds.id(waypoint))) problem.accept("names unknown waypoint " + waypoint);
    }
}
