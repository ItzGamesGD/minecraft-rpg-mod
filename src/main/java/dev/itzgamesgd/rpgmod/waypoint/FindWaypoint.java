package dev.itzgamesgd.rpgmod.waypoint;

import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.core.data.DataFolders;
import dev.itzgamesgd.rpgmod.core.data.Fields;
import dev.itzgamesgd.rpgmod.core.rule.Effect;
import dev.itzgamesgd.rpgmod.core.rule.RuleContext;
import java.util.function.Consumer;

/** {@code {"type": "rpgmod:find_waypoint", "waypoint": "kingdom"}}: the player knows it from now on. */
record FindWaypoint(Waypoints network, String waypoint) implements Effect {
    static FindWaypoint parse(Waypoints network, Fields fields) {
        return new FindWaypoint(network, fields.text("waypoint"));
    }

    @Override
    public void apply(RuleContext ctx) {
        network.find(ctx.player(), waypoint);
    }

    @Override
    public void check(Consumer<String> problem) {
        if (!DataFolders.has("waypoints", RpgIds.id(waypoint))) problem.accept("names unknown waypoint " + waypoint);
    }
}
