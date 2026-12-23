package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.npc.Npcs;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.layout.Trail;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * Decision 0032 in a real new 'RPG' world: a player wakes in the glade, and the road can be walked from there through the
 * camp and the village to the kingdom's gate. Opt-in with {@code -Drpgmod.routeview=true}.
 */
public final class RouteViewClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.routeview")) {
            System.out.println("RPG_ROUTEVIEW_SKIPPED (set -Drpgmod.routeview=true to run)");
            return;
        }
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "peaceful");
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            server.runOnServer(s -> {
                RpgWorldView.command(s, "time set 6000");
                RpgWorldView.command(s, "weather clear");
            });
            RegionLayout layout = server.computeOnServer(s -> RpgWorld.layout(s).orElseThrow());
            double[] at = server.computeOnServer(s -> new double[] {RpgWorldView.player(s).getX(), RpgWorldView.player(s).getZ()});
            if (Math.hypot(at[0] - layout.start().x(), at[1] - layout.start().z()) > 2) {
                throw new AssertionError("a new player stands at " + at[0] + " " + at[1] + ", not at " + layout.start());
            }
            RpgWorldView.shot(context, connection, "routeview-01-start");

            Trail road = layout.trails().getFirst();
            int[] worst = {0, 0, 0};
            // In pieces, so that the server answers in between.
            List<Integer> heights = new ArrayList<>();
            List<String> loose = new ArrayList<>();
            int[] lamps = {0};
            for (int from = 0; from < road.way().size(); from += 20) {
                int first = from;
                heights.addAll(server.computeOnServer(s -> heights(s, layout, road, first, Math.min(first + 20, road.way().size()))));
                server.runOnServer(s -> lamps[0] += lamps(s.overworld(), layout, road, first, Math.min(first + 20, road.way().size()), loose));
            }
            StringBuilder steps = new StringBuilder();
            for (int i = 1; i < heights.size(); i++) {
                if (heights.get(i) == null || heights.get(i - 1) == null) continue;
                int step = Math.abs(heights.get(i) - heights.get(i - 1));
                if (step > 1) steps.append(' ').append(road.way().get(i / 4)).append(" by ").append(step);
                worst[0] = Math.max(worst[0], step);
            }
            System.out.println("RPG_ROUTEVIEW road " + road.way().size() * 4 + " blocks, highest step " + worst[0] + steps
                    + ", lamps " + lamps[0] + ", hanging in the air: " + loose);

            server.runOnServer(s -> RpgWorldView.player(s).setGameMode(GameType.SPECTATOR));
            PlaceLookup.Anchor camp = server.computeOnServer(s -> new RpgWorld().anchor(s, "forest_camp").orElseThrow());
            PlaceLookup.Anchor village = server.computeOnServer(s -> new RpgWorld().anchor(s, "forest_village").orElseThrow());
            int shot = 2;
            for (double part : new double[] {0.045, 0.09, 0.28}) shot = onTheRoad(context, server, connection, road, part, shot);
            // x, z, height above ground, yaw, pitch from the middle of the camp or the village.
            shot = look(context, server, connection, camp, "camp", new int[][] {{0, 54, 0, 180, 2}}, shot);
            shot = look(context, server, connection, village, "village", new int[][] {{0, 72, 0, 180, 2}, {0, 44, 30, 180, 42}, {3, 13, 0, 160, 4},
                    {-44, 3, 8, -90, 14}, {33, 21, 0, -170, 10}, {0, -46, 0, 180, 2}}, shot);
            Set<String> people = server.computeOnServer(s -> people(s, village));
            if (!people.equals(Set.of("village_chief", "village_farmer"))) throw new AssertionError("the village has " + people);
            for (double part : new double[] {0.79, 0.805, 0.93}) shot = onTheRoad(context, server, connection, road, part, shot);
            if (worst[0] > 1) throw new AssertionError("the road has steps one cannot walk up:" + steps);
            if (!loose.isEmpty() || lamps[0] < 15) throw new AssertionError(lamps[0] + " lamps, hanging in the air: " + loose);
            System.out.println("RPG_ROUTEVIEW_COMPLETE");
        }
    }

    private static Set<String> people(MinecraftServer server, PlaceLookup.Anchor village) {
        Set<String> found = new TreeSet<>();
        for (Mannequin m : server.overworld().getEntitiesOfClass(Mannequin.class,
                new net.minecraft.world.phys.AABB(village.x() - 64, -64, village.z() - 64, village.x() + 64, 320, village.z() + 64))) {
            Npcs.idOf(m).ifPresent(found::add);
        }
        return found;
    }

    /** The height one stands at on the middle of the road, for every block of it; null well inside a place, which has streets of its own. */
    private static List<Integer> heights(MinecraftServer server, RegionLayout layout, Trail road, int from, int to) {
        ServerLevel level = server.overworld();
        List<Integer> heights = new ArrayList<>();
        int last = Integer.MIN_VALUE;
        for (int i = from; i < to; i++) {
            RegionLayout.Point a = road.way().get(i);
            RegionLayout.Point b = road.way().get(Math.min(i + 1, road.way().size() - 1));
            for (int s = 0; s < 4; s++) {
                BlockPos column = BlockPos.containing(a.x() + (b.x() - a.x()) * s / 4, 0, a.z() + (b.z() - a.z()) * s / 4);
                if (layout.places().stream().anyMatch(p -> Math.hypot(layout.centerOf(p).x() - a.x(), layout.centerOf(p).z() - a.z()) < p.radius() - 9)) {
                    last = Integer.MIN_VALUE;
                    heights.add(null);
                    continue;
                }
                level.getChunk(column.getX() >> 4, column.getZ() >> 4);
                int start = last == Integer.MIN_VALUE ? RpgWorld.standingSpot(level, column.getX(), column.getZ(), 0).getY() : last;
                int before = last;
                last = standing(level, column, start);
                if (before != Integer.MIN_VALUE && Math.abs(last - before) > 1) System.out.println("RPG_ROUTEVIEW step at " + column.atY(before) + " to "
                        + last + ": " + java.util.stream.IntStream.rangeClosed(-9, 3).mapToObj(y -> level.getBlockState(column.atY(before + y)).getBlock()
                        .getDescriptionId().replace("block.minecraft.", "")).toList());
                heights.add(last);
            }
        }
        return heights;
    }

    /** Counts the lanterns beside the road, and notes the posts that stand on nothing or are sunk into the bank. */
    private static int lamps(ServerLevel level, RegionLayout layout, Trail road, int from, int to, List<String> loose) {
        int found = 0;
        for (int i = from; i < to; i++) {
            RegionLayout.Point p = road.way().get(i);
            if (layout.placeAt(p.x(), p.z()).isPresent()) continue;
            BlockPos middle = BlockPos.containing(p.x(), 0, p.z());
            level.getChunk(middle.getX() >> 4, middle.getZ() >> 4);
            int y = RpgWorld.standingSpot(level, middle.getX(), middle.getZ(), 0).getY();
            for (int side : new int[] {-1, 1}) {
                RegionLayout.Point beside = road.beside(i, side * (road.width() / 2 + 1.6));
                for (int up = -8; up <= 12; up++) {
                    BlockPos lantern = BlockPos.containing(beside.x(), y + up, beside.z());
                    if (!level.getBlockState(lantern).is(Blocks.LANTERN)) continue;
                    found++;
                    BlockPos ground = lantern.below(3);
                    if (level.getBlockState(ground).getCollisionShape(level, ground).isEmpty()) loose.add(lantern.toShortString());
                }
            }
        }
        return found;
    }

    /** Where one can stand in a column, nearest to a height: walks under gates and leaves rather than over them. */
    private static int standing(ServerLevel level, BlockPos column, int near) {
        for (int off = 0; off < 24; off++) {
            for (int y : new int[] {near + off, near - off}) {
                BlockPos feet = column.atY(y);
                if (level.getBlockState(feet.below()).is(BlockTags.LEAVES)) continue;
                if (!level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty()
                        && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                        && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) return y;
            }
        }
        return near + 99;
    }

    private static int onTheRoad(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
                                 Trail road, double part, int shot) {
        int i = (int) (road.way().size() * part);
        RegionLayout.Point a = road.way().get(i);
        RegionLayout.Point b = road.way().get(Math.min(i + 5, road.way().size() - 1));
        float yaw = (float) Math.toDegrees(Math.atan2(-(b.x() - a.x()), b.z() - a.z()));
        server.runOnServer(s -> {
            ServerLevel level = s.overworld();
            BlockPos column = BlockPos.containing(a.x(), 0, a.z());
            level.getChunk(column.getX() >> 4, column.getZ() >> 4);
            int y = standing(level, column, RpgWorld.standingSpot(level, column.getX(), column.getZ(), 0).getY());
            RpgWorldView.player(s).teleportTo(level, a.x(), y + 0.6, a.z(), Set.of(), yaw, 8, true);
        });
        connection.waitForClientboundPackets();
        RpgWorldView.shot(context, connection, "routeview-%02d-road".formatted(shot));
        return shot + 1;
    }

    private static int look(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection,
                            PlaceLookup.Anchor place, String name, int[][] spots, int shot) {
        for (int[] p : spots) {
            RpgWorldView.go(server, connection, place.column(p[0], p[1]), p[2], place.yaw(p[3]), p[4]);
            RpgWorldView.shot(context, connection, "routeview-%02d-%s".formatted(shot++, name));
        }
        return shot;
    }
}
