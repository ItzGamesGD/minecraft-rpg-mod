package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.combat.mob.Goblin;
import dev.itzgamesgd.rpgmod.combat.mob.Goblins;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.npc.Npcs;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import java.util.Set;
import java.util.TreeSet;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Decision 0031 in a real new 'RPG' world: a player starts by the fire of the forest camp, its people are there, no goblin
 * comes near, and in the forest outside they do. Opt-in with {@code -Drpgmod.campview=true}.
 */
public final class CampViewClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.campview")) {
            System.out.println("RPG_CAMPVIEW_SKIPPED (set -Drpgmod.campview=true to run)");
            return;
        }
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "easy");
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            PlaceLookup.Anchor camp = server.computeOnServer(s -> {
                RpgWorldView.command(s, "time set 6000");
                RpgWorldView.command(s, "weather clear");
                return new RpgWorld().anchor(s, "forest_camp").orElseThrow();
            });
            double[] at = server.computeOnServer(s -> new double[] {RpgWorldView.player(s).getX(), RpgWorldView.player(s).getZ()});
            if (Math.hypot(at[0] - camp.x(), at[1] - camp.z() - 10) > 1.5) {
                throw new AssertionError("a new player stands at " + at[0] + " " + at[1] + ", not by the fire of the camp");
            }
            RpgWorldView.shot(context, connection, "campview-01-start");
            context.waitTicks(100);
            Set<String> people = server.computeOnServer(s -> {
                Set<String> found = new TreeSet<>();
                for (Mannequin m : s.overworld().getEntitiesOfClass(Mannequin.class, RpgWorldView.player(s).getBoundingBox().inflate(60))) {
                    Npcs.idOf(m).ifPresent(found::add);
                }
                return found;
            });
            if (!people.equals(Set.of("camp_keeper", "camp_merchant"))) throw new AssertionError("the camp has " + people);
            // Every spot is x, z, height above ground, yaw, pitch.
            int[][] spots = {{0, 34, 22, 180, 38}, {13, 1, 0, -100, 6}, {-9, -5, 0, 75, 2}, {-8, -15, 0, 180, 6}, {0, -22, 0, 180, 0}, {19, 26, 0, -140, 14},
                    {18, -6, 0, 175, 4}};
            String[] names = {"above", "merchant", "lodge", "yard", "gate", "pond", "kitchen"};
            server.runOnServer(s -> RpgWorldView.player(s).setGameMode(GameType.SPECTATOR));
            for (int i = 0; i < spots.length; i++) {
                int[] p = spots[i];
                RpgWorldView.go(server, connection, camp.column(p[0], p[1]), p[2], camp.yaw(p[3]), p[4]);
                RpgWorldView.shot(context, connection, "campview-0" + (i + 2) + "-" + names[i]);
            }

            // Out into the forest by day, and wait for the first of them.
            server.runOnServer(s -> RpgWorldView.player(s).setGameMode(GameType.CREATIVE));
            RpgWorldView.go(context, server, connection, camp.column(70, -110), 0);
            int goblins = 0;
            for (int i = 0; i < 60 && goblins == 0; i++) {
                context.waitTicks(20);
                goblins = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(Goblin.class,
                        RpgWorldView.player(s).getBoundingBox().inflate(100)).size());
            }
            if (goblins == 0) throw new AssertionError("no goblin came out in a minute of daylight");
            RpgWorldView.shot(context, connection, "campview-09-forest");
            // One that is led to the gate gives up, and one put down inside leaves.
            server.runOnServer(s -> {
                RpgWorldView.command(s, "kill @e[type=!minecraft:player,type=!minecraft:mannequin]");
                RpgWorldView.player(s).setGameMode(GameType.SURVIVAL);
            });
            RpgWorldView.go(context, server, connection, camp.column(0, -20), camp.yaw(180));
            context.waitFor(c -> c.player.onGround(), RpgWorldView.CHUNK_TIMEOUT);
            server.runOnServer(s -> {
                for (int z : new int[] {-44, -30}) {
                    var column = camp.column(0, z);
                    int y = s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
                    Goblins.type(Goblin.Kind.OLIVEEAR).spawn(s.overworld(), column.atY(y), EntitySpawnReason.COMMAND).setPersistenceRequired();
                }
            });
            context.waitTicks(200);
            double[] nearest = server.computeOnServer(s -> new double[] {s.overworld().getEntitiesOfClass(Goblin.class,
                    RpgWorldView.player(s).getBoundingBox().inflate(80)).stream()
                    .mapToDouble(g -> Math.hypot(g.getX() - camp.x(), g.getZ() - camp.z())).min().orElse(0), RpgWorldView.player(s).getHealth()});
            if (nearest[0] < 37) throw new AssertionError("a goblin is still inside the camp, " + nearest[0] + " from its middle");
            if (nearest[1] < 20) throw new AssertionError("someone inside the camp was hurt: " + nearest[1]);
            blowsStopAtTheGate(context, server, connection, camp);
            System.out.println("RPG_CAMPVIEW_COMPLETE goblins " + goblins + ", kept " + Math.round(nearest[0]) + " away");
        }
    }

    /** Someone who steps into the camp while a goblin is already swinging is not hit, whatever tick it is on. */
    private static void blowsStopAtTheGate(ClientGameTestContext context, TestDedicatedServerContext server,
                                           TestDedicatedServerConnection connection, PlaceLookup.Anchor camp) {
        for (int round = 0; round < 6; round++) {
            RpgWorldView.go(server, connection, camp.column(0, -44), 0, camp.yaw(0), 0);
            server.runOnServer(s -> {
                RpgWorldView.command(s, "kill @e[type=!minecraft:player,type=!minecraft:mannequin]");
                RpgWorldView.player(s).setHealth(20);
                var column = camp.column(0, -42);
                int y = s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
                Goblin goblin = Goblins.type(Goblin.Kind.OLIVEEAR).spawn(s.overworld(), column.atY(y), EntitySpawnReason.COMMAND);
                // Rooted, so that the player ends up within its reach.
                goblin.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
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
            RpgWorldView.go(server, connection, camp.column(0, -40), 0, camp.yaw(180), 0);
            context.waitTicks(12);
            float health = server.computeOnServer(s -> RpgWorldView.player(s).getHealth());
            if (health < 20) throw new AssertionError("round " + round + ": hit inside the camp by a swing that began outside, health " + health);
        }
    }
}
