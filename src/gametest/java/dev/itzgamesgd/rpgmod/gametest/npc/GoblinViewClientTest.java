package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.combat.pack.PackKeeper;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Decisions 0028 and 0033 in a real new 'RPG' world: goblins come out in the forest by day, and leave the village and anyone in it alone. Opt-in with {@code -Drpgmod.goblinview=true}.
 */
public final class GoblinViewClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.goblinview")) {
            System.out.println("RPG_GOBLINVIEW_SKIPPED (set -Drpgmod.goblinview=true to run)");
            return;
        }
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "easy");
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            PlaceLookup.Anchor village = server.computeOnServer(s -> {
                RpgWorldView.command(s, "time set 6000");
                RpgWorldView.command(s, "weather clear");
                // Off in a new world (decision 0042).
                RpgWorldView.command(s, "gamerule spawn_monsters true");
                return new RpgWorld().anchor(s, "forest_village").orElseThrow();
            });
            // Out into the forest by day, and wait for the first of them.
            server.runOnServer(s -> RpgWorldView.player(s).setGameMode(GameType.CREATIVE));
            RpgWorldView.go(context, server, connection, village.column(70, 130), 0);
            int goblins = 0;
            for (int i = 0; i < 60 && goblins == 0; i++) {
                context.waitTicks(20);
                // The packs beside the road are there anyway.
                goblins = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(Goblin.class,
                        RpgWorldView.player(s).getBoundingBox().inflate(100), g -> !g.entityTags().contains(PackKeeper.TAG)).size());
            }
            if (goblins == 0) throw new AssertionError("no goblin came out in a minute of daylight");
            RpgWorldView.shot(context, connection, "goblinview-01-forest");
            // One that is led to the gate gives up, and one put down inside leaves.
            server.runOnServer(s -> {
                RpgWorldView.command(s, "kill @e[type=!minecraft:player,type=!minecraft:mannequin]");
                RpgWorldView.player(s).setGameMode(GameType.SURVIVAL);
            });
            RpgWorldView.go(context, server, connection, village.column(0, -38), village.yaw(180));
            context.waitFor(c -> c.player.onGround(), RpgWorldView.CHUNK_TIMEOUT);
            server.runOnServer(s -> {
                for (int z : new int[] {-62, -48}) {
                    var column = village.column(0, z);
                    int y = s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
                    Goblins.type(Goblin.Kind.OLIVEEAR).spawn(s.overworld(), column.atY(y), EntitySpawnReason.COMMAND).setPersistenceRequired();
                }
            });
            context.waitTicks(200);
            double[] nearest = server.computeOnServer(s -> new double[] {s.overworld().getEntitiesOfClass(Goblin.class,
                    RpgWorldView.player(s).getBoundingBox().inflate(80)).stream()
                    .mapToDouble(g -> Math.hypot(g.getX() - village.x(), g.getZ() - village.z())).min().orElse(0), RpgWorldView.player(s).getHealth()});
            if (nearest[0] < 55) throw new AssertionError("a goblin is still inside the village, " + nearest[0] + " from its middle");
            if (nearest[1] < 20) throw new AssertionError("someone inside the village was hurt: " + nearest[1]);
            blowsStopAtTheGate(context, server, connection, village);
            System.out.println("RPG_GOBLINVIEW_COMPLETE goblins " + goblins + ", kept " + Math.round(nearest[0]) + " away");
        }
    }

    /** Someone who steps into the village while a goblin is already swinging is not hit, whatever tick it is on. */
    private static void blowsStopAtTheGate(ClientGameTestContext context, TestDedicatedServerContext server,
                                           TestDedicatedServerConnection connection, PlaceLookup.Anchor village) {
        for (int round = 0; round < 6; round++) {
            RpgWorldView.go(server, connection, village.column(0, -62), 0, village.yaw(0), 0);
            server.runOnServer(s -> {
                RpgWorldView.command(s, "kill @e[type=!minecraft:player,type=!minecraft:mannequin]");
                RpgWorldView.player(s).setHealth(20);
                var column = village.column(0, -60);
                int y = s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
                Goblin goblin = Goblins.type(Goblin.Kind.OLIVEEAR).spawn(s.overworld(), column.atY(y), EntitySpawnReason.COMMAND);
                // Rooted, so that the player ends up within its reach.
                goblin.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
                goblin.keepPlain();
                goblin.setTarget(RpgWorldView.player(s));
            });
            boolean swinging = false;
            for (int i = 0; i < 100 && !swinging; i++) {
                context.waitTicks(1);
                swinging = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(Goblin.class,
                        RpgWorldView.player(s).getBoundingBox().inflate(6)).stream().anyMatch(Goblin::windingUp));
            }
            if (!swinging) throw new AssertionError("the goblin at the gate never swung");
            context.waitTicks(3);
            server.runOnServer(s -> RpgWorldView.player(s).setHealth(20));
            RpgWorldView.go(server, connection, village.column(0, -58), 0, village.yaw(180), 0);
            context.waitTicks(12);
            float health = server.computeOnServer(s -> RpgWorldView.player(s).getHealth());
            if (health < 20) throw new AssertionError("round " + round + ": hit inside the village by a swing that began outside, health " + health);
        }
    }
}
