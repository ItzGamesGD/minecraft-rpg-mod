package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.pack.PackKeeper;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.waypoint.WaypointModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.layout.Trail;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Decision 0053: the first hunting ground stands in the forest with level, open glades, each with its pack, and the
 * goblins beside the road leave whoever has done the first quest alone. Runs only with {@code -Drpgmod.huntview=true}.
 */
public final class HuntViewClientTest implements FabricClientGameTest {
    /** As in tools/structures/rpg/grounds.py: x, z, radius, and how many the pack has. */
    private static final Map<String, int[]> GLADES = new TreeMap<>(Map.of("outer_1", new int[] {-18, 27, 8, 3}, "outer_2", new int[] {20, 19, 8, 3},
            "outer_3", new int[] {33, -6, 8, 4}, "inner_1", new int[] {7, -4, 8, 4}, "inner_2", new int[] {-27, -5, 8, 4}, "elite", new int[] {-3, -31, 11, 3}));

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.huntview")) {
            System.out.println("RPG_HUNTVIEW_SKIPPED (set -Drpgmod.huntview=true to run)");
            return;
        }
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "normal");
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            RegionLayout layout = server.computeOnServer(s -> RpgWorld.layout(s).orElseThrow());
            PlaceLookup.Anchor ground = server.computeOnServer(s -> {
                RpgWorldView.command(s, "execute as @a run rpgmod class choose swordsman");
                RpgWorldView.player(s).setGameMode(GameType.CREATIVE);
                return new RpgWorld().anchor(s, "forest_hunting").orElseThrow();
            });

            // The road first: its goblins are there until the first quest is done.
            Trail road = layout.trails().getFirst();
            BlockPos pack = at(road, 585);
            RpgWorldView.go(context, server, connection, at(road, 635), 0);
            awaitPack(context, server, pack, 3);
            server.runOnServer(s -> {
                QuestSkips.to(RpgWorldView.player(s), "guild_start", 0);
            });
            awaitPack(context, server, pack, 0);
            BlockPos before = at(road, 590);
            RegionLayout.Point on = road.way().get((int) Math.round(597 / Trail.STEP));
            RpgWorldView.go(context, server, connection, before, yaw(on.x() - before.getX(), on.z() - before.getZ()));
            RpgWorldView.shot(context, connection, "huntview-01-road");

            RpgWorldView.go(context, server, connection, ground.column(0, 68), ground.yaw(180));
            RpgWorldView.shot(context, connection, "huntview-02-path");
            awaitPack(context, server, ground.column(-18, 27), 3);
            RpgWorldView.go(context, server, connection, ground.column(0, 46), ground.yaw(180));
            context.waitTicks(40);
            if (!server.computeOnServer(s -> WaypointModule.waypoints().found(RpgWorldView.player(s))).contains("goblin_ground")) throw new AssertionError("its waypoint was not found");
            RpgWorldView.shot(context, connection, "huntview-03-entrance");
            RpgWorldView.go(context, server, connection, ground.column(-4, 0), 0);
            for (var glade : GLADES.entrySet()) {
                int[] g = glade.getValue();
                List<Goblin> there = awaitPack(context, server, ground.column(glade.getKey().equals("elite") ? 1 : g[0], g[1]), g[3]);
                System.out.println("RPG_HUNTVIEW " + glade.getKey() + " " + there.stream().map(m -> m.kind().id()).toList());
            }
            String state = server.computeOnServer(s -> ground(s, ground));
            System.out.println("RPG_HUNTVIEW ground: " + state);
            see(context, server, connection, ground, 9, 17, 20, 19, "huntview-04-outer");
            see(context, server, connection, ground, 18, -5, 7, -4, "huntview-05-inner");
            see(context, server, connection, ground, -13, -31, 4, -31, "huntview-06-elite");
            server.runOnServer(s -> RpgWorldView.player(s).setGameMode(GameType.SPECTATOR));
            RpgWorldView.go(server, connection, ground.column(0, 62), 48, ground.yaw(180), 42);
            RpgWorldView.shot(context, connection, "huntview-07-above");
            if (state.startsWith("WRONG")) throw new AssertionError(state);
            System.out.println("RPG_HUNTVIEW_COMPLETE");
        }
    }

    private static BlockPos at(Trail road, int at) {
        RegionLayout.Point p = road.way().get((int) Math.round(at / Trail.STEP));
        return BlockPos.containing(p.x(), 0, p.z());
    }

    private static float yaw(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    private static void see(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
                            PlaceLookup.Anchor ground, int x, int z, int toX, int toZ, String name) {
        RpgWorldView.go(context, server, connection, ground.column(x, z), ground.yaw(yaw(toX - x, toZ - z)));
        RpgWorldView.shot(context, connection, name);
    }

    /** Waits until this many stand around this spot, and no more. */
    private static List<Goblin> awaitPack(ClientGameTestContext context, TestDedicatedServerContext server, BlockPos home, int count) {
        List<Goblin> found = List.of();
        for (int i = 0; i < 40; i++) {
            found = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(Goblin.class, RpgWorldView.player(s).getBoundingBox().inflate(140),
                    g -> g.entityTags().contains(PackKeeper.TAG) && Math.hypot(g.getHomePosition().getX() - home.getX(), g.getHomePosition().getZ() - home.getZ()) < 3));
            if (found.size() == count) return found;
            context.waitTicks(10);
        }
        throw new AssertionError("around " + home + " there are " + found.size() + ", not " + count);
    }

    /** Every glade is level and open to the sky, and nothing of the forest grew into the ground. */
    private static String ground(MinecraftServer server, PlaceLookup.Anchor ground) {
        var level = server.overworld();
        StringBuilder wrong = new StringBuilder();
        GLADES.forEach((name, g) -> {
            BlockPos middle = ground.column(g[0], g[1]);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, middle.getX(), middle.getZ());
            int uneven = 0;
            for (BlockPos at : BlockPos.betweenClosed(middle.offset(-g[2], 0, -g[2]), middle.offset(g[2], 0, g[2]))) {
                if (Math.hypot(at.getX() - middle.getX(), at.getZ() - middle.getZ()) <= g[2] && level.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ()) != y) uneven++;
            }
            if (uneven > 0) wrong.append(name).append(" has ").append(uneven).append(" columns that are not level; ");
        });
        BlockPos middle = ground.column(0, 0);
        int y = level.getHeight(Heightmap.Types.OCEAN_FLOOR, ground.column(0, 45).getX(), ground.column(0, 45).getZ());
        Map<String, Integer> grown = new TreeMap<>();
        for (BlockPos at : BlockPos.betweenClosed(middle.offset(-43, y - 2, -43), middle.offset(43, y + 20, 43))) {
            if (Math.hypot(at.getX() - middle.getX(), at.getZ() - middle.getZ()) > 43) continue;
            BlockState state = level.getBlockState(at);
            if (state.is(Blocks.OAK_LOG) || state.is(Blocks.BIRCH_LOG) || state.is(BlockTags.LEAVES) && !state.getValueOrElse(LeavesBlock.PERSISTENT, true)) {
                grown.merge(state.getBlock().getDescriptionId(), 1, Integer::sum);
            }
        }
        if (!grown.isEmpty()) wrong.append("the forest grew in: ").append(grown);
        return wrong.isEmpty() ? "level and open, at " + y + " in " + level.getBiome(middle.atY(y)).getRegisteredName() : "WRONG " + wrong;
    }
}
