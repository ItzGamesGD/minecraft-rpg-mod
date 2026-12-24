package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.pack.PackKeeper;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.layout.Trail;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameType;

/**
 * Decision 0035 in a real new 'RPG' world: by day both packs stand beside the road to the village, come at whoever
 * passes, and go back when that one gets away. Opt-in with {@code -Drpgmod.packview=true}.
 */
public final class PackViewClientTest implements FabricClientGameTest {
    /** Where the two packs are along the road, as their files say. */
    private static final int[] PACKS = {175, 270};

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.packview")) {
            System.out.println("RPG_PACKVIEW_SKIPPED (set -Drpgmod.packview=true to run)");
            return;
        }
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "normal");
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            RpgWorldView.korean(context);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            RegionLayout layout = server.computeOnServer(s -> RpgWorld.layout(s).orElseThrow());
            Trail road = layout.trails().getFirst();
            String rules = server.computeOnServer(s -> {
                var r = s.overworld().getGameRules();
                return r.get(net.minecraft.world.level.gamerules.GameRules.ADVANCE_TIME) + " " + r.get(net.minecraft.world.level.gamerules.GameRules.KEEP_INVENTORY)
                        + " " + r.get(net.minecraft.world.level.gamerules.GameRules.SPAWN_MONSTERS);
            });
            if (!rules.equals("false true false")) throw new AssertionError("a new world should come settled, has " + rules);
            server.runOnServer(s -> {
                RpgWorldView.command(s, "time set 6000");
                RpgWorldView.command(s, "weather clear");
                RpgWorldView.player(s).setGameMode(GameType.CREATIVE);
            });
            int shot = 1;
            for (int at : PACKS) {
                stand(server, connection, road, at - 48);
                RpgWorldView.shot(context, connection, "packview-0" + shot++ + "-from-afar");
                List<BlockPos> pack = pack(context, server, road, at);
                System.out.println("RPG_PACKVIEW pack at " + at + ": " + pack + ", road at " + road.way().get((int) Math.round(at / Trail.STEP)));
                if (pack.size() != 3) throw new AssertionError("the pack at " + at + " has " + pack.size());
                stand(server, connection, road, at - 13);
                RpgWorldView.shot(context, connection, "packview-0" + shot++ + "-near");
            }
            // One that can be hurt walks up to the second pack, and is chased; from there it gets away.
            server.runOnServer(s -> RpgWorldView.player(s).setGameMode(GameType.SURVIVAL));
            // Step by step, at about the pace of someone walking: a bush may hide them from each other for a while.
            int passed = PACKS[1] - 12;
            boolean chased = false;
            for (; passed <= PACKS[1] + 12 && !chased; passed += 4) {
                stand(server, connection, road, passed);
                context.waitTicks(20);
                chased = server.computeOnServer(s -> goblins(s).stream().anyMatch(g -> g.getTarget() == RpgWorldView.player(s)));
            }
            if (!chased) throw new AssertionError("the pack let someone pass");
            System.out.println("RPG_PACKVIEW seen " + (passed - 4 - PACKS[1]) + " blocks from the middle of the pack");
            // And reached, by someone who just stands there (decision 0042).
            boolean reached = false;
            for (int i = 0; i < 40 && !reached; i++) {
                context.waitTicks(5);
                reached = server.computeOnServer(s -> goblins(s).stream().anyMatch(g -> g.distanceTo(RpgWorldView.player(s)) < 3));
            }
            if (!reached) throw new AssertionError("the pack never came close");
            RpgWorldView.shot(context, connection, "packview-0" + shot + "-chased");
            stand(server, connection, road, PACKS[1] - 60);
            context.waitTicks(300);
            double farthest = server.computeOnServer(s -> goblins(s).stream().filter(g -> g.getHomePosition().distToCenterSqr(g.position()) < 90 * 90)
                    .mapToDouble(g -> Math.sqrt(g.getHomePosition().distToCenterSqr(g.position()))).max().orElse(-1));
            if (farthest < 0 || farthest > 14) throw new AssertionError("the pack did not go home, one is " + farthest + " away");
            System.out.println("RPG_PACKVIEW_COMPLETE farthest from home " + Math.round(farthest));
        }
    }

    private static List<Goblin> goblins(MinecraftServer s) {
        return s.overworld().getEntitiesOfClass(Goblin.class, RpgWorldView.player(s).getBoundingBox().inflate(120), g -> g.entityTags().contains(PackKeeper.TAG));
    }

    /** The pack at this stretch of the road, once it is there. */
    private static List<BlockPos> pack(ClientGameTestContext context, TestDedicatedServerContext server, Trail road, int at) {
        RegionLayout.Point there = road.way().get((int) Math.round(at / Trail.STEP));
        for (int i = 0; i < 30; i++) {
            List<BlockPos> found = server.computeOnServer(s -> goblins(s).stream()
                    .filter(g -> Math.hypot(g.getHomePosition().getX() - there.x(), g.getHomePosition().getZ() - there.z()) < 10).map(Goblin::blockPosition).toList());
            if (!found.isEmpty()) return found;
            context.waitTicks(20);
        }
        return List.of();
    }

    /** On the road, looking along it. */
    private static void stand(TestDedicatedServerContext server, TestDedicatedServerConnection connection, Trail road, int at) {
        RegionLayout.Point a = road.way().get((int) Math.round(at / Trail.STEP));
        RegionLayout.Point b = road.way().get((int) Math.round(at / Trail.STEP) + 3);
        float yaw = (float) Math.toDegrees(Math.atan2(-(b.x() - a.x()), b.z() - a.z()));
        RpgWorldView.go(server, connection, BlockPos.containing(a.x(), 0, a.z()), 0, yaw, 4);
    }
}
