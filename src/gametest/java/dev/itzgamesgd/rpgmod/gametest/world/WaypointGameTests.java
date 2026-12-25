package dev.itzgamesgd.rpgmod.gametest.world;

import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.SurvivalPlayer;
import dev.itzgamesgd.rpgmod.waypoint.WaypointModule;
import dev.itzgamesgd.rpgmod.waypoint.WaypointStone;
import dev.itzgamesgd.rpgmod.waypoint.Waypoints;
import dev.itzgamesgd.rpgmod.waypoint.WaypointsView;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

/** Decision 0052: what is remembered about waypoints and what is refused. The way itself needs the RPG world: see {@code -Drpgmod.hubview}. */
public final class WaypointGameTests {
    @GameTest
    public void aWaypointIsFoundOnceAndKept(GameTestHelper ctx) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        Waypoints waypoints = WaypointModule.waypoints();
        ctx.assertTrue(waypoints.ids().indexOf("kingdom") == 0 && waypoints.ids().contains("forest_village"), "the kingdom comes first, the order is " + waypoints.ids());
        ctx.assertTrue(waypoints.find(player, "forest_village") && !waypoints.find(player, "forest_village"), "it is found once");
        ctx.assertTrue(!waypoints.find(player, "nowhere"), "and only if there is one");
        ctx.assertTrue(waypoints.found(player).equals(Set.of("forest_village")), "found are " + waypoints.found(player));
        WaypointsView view = waypoints.view(player, "forest_village");
        ctx.assertTrue(view.found().stream().map(WaypointsView.Entry::id).toList().equals(List.of("forest_village")) && view.found().getFirst().here()
                && view.missing() == waypoints.ids().size() - 1, "the window shows " + view);
        PlayerProfiles.of(ctx.getLevel().getServer()).update(player.getUUID(), p -> p.withoutClass());
        ctx.assertTrue(waypoints.found(player).size() == 1, "giving up the class keeps it");
        waypoints.forget(player);
        ctx.assertTrue(waypoints.found(player).isEmpty(), "until it is taken away");
        leave(ctx, player);
    }

    @GameTest
    public void onlyFoundWaypointsCanBeTravelledTo(GameTestHelper ctx) {
        ServerPlayer player = SurvivalPlayer.join(ctx);
        Waypoints waypoints = WaypointModule.waypoints();
        waypoints.find(player, "kingdom");
        ctx.assertTrue(waypoints.travel(player, "kingdom", "forest_village") == Waypoints.Outcome.NOT_FOUND, "not one the player has never been to");
        ctx.assertTrue(waypoints.travel(player, "kingdom", "kingdom") == Waypoints.Outcome.HERE, "nor where they are");
        ctx.assertTrue(waypoints.travel(player, "kingdom", "No such: thing!") == Waypoints.Outcome.UNKNOWN, "nor nonsense from a client");
        leave(ctx, player);
    }

    /** Anything the game cannot read in one of its parts, a block of another version for example, ends in an exception. */
    @GameTest
    public void aStoneIsCompleteAndThereIsOnlyOne(GameTestHelper ctx) {
        BlockPos at = ctx.absolutePos(new BlockPos(3, 2, 3));
        WaypointStone.ensure(ctx.getLevel(), "test", "waypoint.rpgmod.kingdom", at);
        List<Entity> parts = parts(ctx, at);
        ctx.assertTrue(parts.size() == 7, "five blocks, a name and something to touch, not " + parts.size());
        WaypointStone.ensure(ctx.getLevel(), "test", "waypoint.rpgmod.kingdom", at);
        ctx.assertTrue(parts(ctx, at).equals(parts), "a second look changes nothing");
        parts.getFirst().discard();
        WaypointStone.ensure(ctx.getLevel(), "test", "waypoint.rpgmod.kingdom", at);
        ctx.assertTrue(parts(ctx, at).size() == 7, "one with a part missing is made anew");
        parts(ctx, at).forEach(Entity::discard);
        ctx.succeed();
    }

    private static List<Entity> parts(GameTestHelper ctx, BlockPos at) {
        return ctx.getLevel().getEntitiesOfClass(Entity.class, new AABB(at).inflate(2, 5, 2), e -> e.entityTags().contains("rpgmod.waypoint.test"));
    }

    private static void leave(GameTestHelper ctx, ServerPlayer player) {
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }
}
