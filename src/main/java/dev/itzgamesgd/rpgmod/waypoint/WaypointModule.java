package dev.itzgamesgd.rpgmod.waypoint;

import dev.itzgamesgd.rpgmod.core.CombatLookup;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.RpgModule;
import dev.itzgamesgd.rpgmod.core.RpgServices;
import dev.itzgamesgd.rpgmod.core.rule.Rules;
import java.util.Optional;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;

/** Waypoints, which the player finds on foot and then travels between (decision 0052). */
public final class WaypointModule implements RpgModule {
    private static volatile Waypoints waypoints;

    @Override
    public String id() {
        return "waypoint";
    }

    @Override
    public void initialize(RpgServices services) {
        // Combat starts later than this.
        Waypoints network = new Waypoints(services.require(PlaceLookup.class), () -> services.find(CombatLookup.class));
        waypoints = network;
        Rules.effect("rpgmod:find_waypoint", fields -> FindWaypoint.parse(network, fields));
        Rules.condition("rpgmod:waypoint_found", fields -> new WaypointFound(network, fields.text("waypoint")));
        ServerTickEvents.END_SERVER_TICK.register(network::tick);
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> network.register(dispatcher));
        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> network.forget(listener.getPlayer().getUUID()));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer player) network.fell(player);
        });
        // The story, which may want them somewhere else, listens after this.
        ServerPlayerEvents.AFTER_RESPAWN.register((before, player, alive) -> network.respawned(player));
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            // Tags are not sent to clients, so only the server can tell what this is.
            if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer server)) return InteractionResult.PASS;
            Optional<String> id = WaypointStone.FIXTURE.idOf(entity);
            id.ifPresent(at -> network.use(server, at));
            return id.isPresent() ? InteractionResult.SUCCESS : InteractionResult.PASS;
        });
    }

    /** The installed waypoints, for tests and for the client that draws their window. */
    public static Waypoints waypoints() {
        return waypoints;
    }
}
