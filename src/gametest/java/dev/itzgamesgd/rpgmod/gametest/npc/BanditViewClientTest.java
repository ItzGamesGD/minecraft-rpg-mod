package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.combat.boss.BossSites;
import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * Decision 0040 in a real new 'RPG' world: the clearing beside the road is open, whoever was asked and walks in meets
 * the bandit chief and his men, running away leaves it quiet and asks to try again, and once he has fallen he stays
 * away. Opt-in with {@code -Drpgmod.banditview=true}.
 */
public final class BanditViewClientTest implements FabricClientGameTest {
    private ClientGameTestContext context;
    private TestDedicatedServerContext server;
    private TestDedicatedServerConnection connection;
    private PlaceLookup.Anchor clearing;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.banditview")) {
            System.out.println("RPG_BANDITVIEW_SKIPPED (set -Drpgmod.banditview=true to run)");
            return;
        }
        System.setProperty("rpgmod.classSelect.autoOpen", "false");
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext started = RpgWorldView.create(context, "easy");
             TestDedicatedServerConnection joined = started.connect()) {
            this.context = context;
            server = started;
            connection = joined;
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            clearing = server.computeOnServer(s -> new RpgWorld().anchor(s, "forest_clearing").orElseThrow());
            server.runOnServer(s -> {
                command(s, "time set 6000");
                command(s, "weather clear");
                command(s, "gamerule advance_time false");
                command(s, "gamerule spawn_mobs false");
                command(s, "execute as @a run rpgmod class choose swordsman");
                command(s, "rpgmod moves unlock @a[limit=1]");
                // The first two quests and the request of the third.
                QuestSkips.to(RpgWorldView.player(s), "bandit_chief", 1);
                command(s, "effect give @a minecraft:resistance infinite 4 true");
                RpgWorldView.player(s).setGameMode(GameType.SPECTATOR);
            });
            go(0, 0, 34, 0, 90);
            RpgWorldView.shot(context, connection, "banditview-00-from-above");
            server.runOnServer(s -> {
                int trees = trees(s);
                if (trees > 0) throw new AssertionError(trees + " blocks of trees stand in the middle of the clearing");
            });
            server.runOnServer(s -> RpgWorldView.player(s).setGameMode(GameType.SURVIVAL));
            go(-28, 1, 0, clearing.yaw(-90), 0);
            context.waitTicks(20);
            RpgWorldView.shot(context, connection, "banditview-01-the-way-in");
            if (server.computeOnServer(s -> BossSites.out() != null)) throw new AssertionError("he came out before anyone walked in");
            go(-10, 0, 0, clearing.yaw(-90), 0);
            waitFor(s -> BossSites.out() != null, 100, "nobody came out");
            context.waitTicks(15);
            context.takeScreenshot("banditview-02-he-comes-out");
            waitFor(s -> BossSites.out() != null && BossSites.out().fighting(), 200, "he never began to fight");
            int men = server.computeOnServer(BanditViewClientTest::men);
            if (men != 2) throw new AssertionError("two men should close the way, there are " + men);
            context.waitTicks(30);
            server.runOnServer(s -> {
                BlockPos middle = clearing.column(0, 0);
                for (var mob : s.overworld().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, new AABB(RpgWorldView.player(s).blockPosition()).inflate(64),
                        m -> m instanceof Goblin || m instanceof dev.itzgamesgd.rpgmod.combat.boss.Boss)) {
                    System.out.println("RPG_BANDITVIEW " + mob.getType().toShortString() + " at " + (mob.getBlockX() - middle.getX()) + " " + (mob.getBlockY() - middle.getY())
                            + " " + (mob.getBlockZ() - middle.getZ()));
                }
                System.out.println("RPG_BANDITVIEW player at " + (RpgWorldView.player(s).getBlockX() - middle.getX()) + " " + (RpgWorldView.player(s).getBlockZ() - middle.getZ()));
            });
            context.takeScreenshot("banditview-03-the-fight");
            context.runOnClient(c -> c.player.setYRot(clearing.yaw(90)));
            context.waitTicks(10);
            context.takeScreenshot("banditview-04-the-way-behind");
            // A look from above, quicker than it takes him to give up.
            server.runOnServer(s -> RpgWorldView.player(s).setGameMode(GameType.SPECTATOR));
            go(-4, 0, 17, 0, 90);
            context.waitTicks(20);
            context.takeScreenshot("banditview-04b-from-above-in-the-fight");
            server.runOnServer(s -> RpgWorldView.player(s).setGameMode(GameType.SURVIVAL));
            // Away: he goes back among the trees, and it asks to try again.
            go(-48, 1, 0, clearing.yaw(-90), 0);
            waitFor(s -> BossSites.out() == null, 500, "he should be gone once everyone has left");
            context.waitTicks(30);
            if (server.computeOnServer(BanditViewClientTest::men) != 0) throw new AssertionError("his men should be gone with him");
            String objective = server.computeOnServer(s -> QuestModule.quests().objective(RpgWorldView.player(s)).orElseThrow().toString());
            if (!objective.contains("bandit_chief.again")) throw new AssertionError("it should ask to try again, says " + objective);
            context.takeScreenshot("banditview-05-try-again");
            go(-10, 0, 0, clearing.yaw(-90), 0);
            waitFor(s -> BossSites.out() != null && BossSites.out().fighting(), 100, "he should come out again, and sooner");
            server.runOnServer(s -> command(s, "damage @e[type=rpgmod:bandit_chief,limit=1] 100000 minecraft:player_attack by @a[limit=1]"));
            context.waitTicks(20);
            server.runOnServer(s -> {
                String text = QuestModule.quests().objective(RpgWorldView.player(s)).orElseThrow().toString();
                if (!text.contains("bandit_chief.report")) throw new AssertionError("the kill should end the fight, says " + text);
                if (!PlayerProfiles.of(s).get(RpgWorldView.player(s).getUUID()).unlocks().contains("bandit_chief_down")) throw new AssertionError("the way should be open");
                if (men(s) != 0) throw new AssertionError("his men should fall back with him");
            });
            context.takeScreenshot("banditview-06-fallen");
            // Who has beaten him waits ten minutes for him.
            go(-48, 1, 0, clearing.yaw(-90), 0);
            context.waitTicks(40);
            go(-10, 0, 0, clearing.yaw(-90), 0);
            context.waitTicks(100);
            if (server.computeOnServer(s -> BossSites.out() != null)) throw new AssertionError("he is back far too soon");
            System.out.println("RPG_BANDITVIEW_COMPLETE");
        }
    }

    private static void command(MinecraftServer server, String command) {
        RpgWorldView.command(server, command);
    }

    /** Puts the player at a column of the clearing, on the ground or so far above it. */
    private void go(int dx, int dz, int above, float yaw, float pitch) {
        RpgWorldView.go(server, connection, clearing.column(dx, dz), above, yaw, pitch);
        context.waitTicks(5);
    }

    private void waitFor(java.util.function.Predicate<MinecraftServer> met, int ticks, String otherwise) {
        for (int i = 0; i < ticks; i++) {
            if (server.computeOnServer(s -> met.test(s))) return;
            context.waitTick();
        }
        throw new AssertionError(otherwise);
    }

    private static int men(MinecraftServer server) {
        return server.overworld().getEntitiesOfClass(Goblin.class, new AABB(RpgWorldView.player(server).blockPosition()).inflate(64),
                g -> g.kind() == Goblin.Kind.BANDIT && g.isAlive()).size();
    }

    /** Blocks of the forest's trunks within the open middle of the clearing, at the height of a person and above. */
    private int trees(MinecraftServer server) {
        var level = server.overworld();
        BlockPos middle = clearing.column(0, 0);
        level.getChunk(middle.getX() >> 4, middle.getZ() >> 4);
        int ground = level.getHeight(Heightmap.Types.OCEAN_FLOOR, middle.getX(), middle.getZ());
        int found = 0;
        for (BlockPos at : BlockPos.betweenClosed(middle.getX() - 15, ground, middle.getZ() - 15, middle.getX() + 15, ground + 8, middle.getZ() + 15)) {
            if (Math.hypot(at.getX() - middle.getX(), at.getZ() - middle.getZ()) > 15) continue;
            var state = level.getBlockState(at);
            if (state.is(Blocks.OAK_LOG) || state.is(Blocks.BIRCH_LOG)) found++;
        }
        return found;
    }
}
