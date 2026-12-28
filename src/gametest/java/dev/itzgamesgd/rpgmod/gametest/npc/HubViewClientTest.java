package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.client.gear.ExchangeScreen;
import dev.itzgamesgd.rpgmod.client.gear.ShopScreen;
import dev.itzgamesgd.rpgmod.client.npc.DialogueScreen;
import dev.itzgamesgd.rpgmod.client.waypoint.WaypointScreen;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.waypoint.WaypointModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;

/** Decision 0052 in the real 'RPG' world: finding both waypoints on foot, going back and forth, and the money changer. Opt-in with {@code -Drpgmod.hubview=true}. */
public final class HubViewClientTest implements FabricClientGameTest {
    private static final int CHUNK_TIMEOUT = RpgWorldView.CHUNK_TIMEOUT;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.hubview")) {
            System.out.println("RPG_HUBVIEW_SKIPPED (set -Drpgmod.hubview=true to run)");
            return;
        }
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "peaceful");
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            PlaceLookup.Anchor village = server.computeOnServer(s -> new RpgWorld().anchor(s, "forest_village").orElseThrow());
            PlaceLookup.Anchor town = server.computeOnServer(s -> {
                RpgWorldView.command(s, "execute as @a run rpgmod class choose swordsman");
                RpgWorldView.command(s, "rpgmod unlock give @a bandit_chief_down");
                RpgWorldView.player(s).setGameMode(GameType.CREATIVE);
                return new RpgWorld().anchor(s, "plains_town").orElseThrow();
            });
            RpgWorldView.go(context, server, connection, village.column(0, 22), village.yaw(180));
            stone(context, server, village.column(0, 3));
            RpgWorldView.shot(context, connection, "hubview-01-village");
            found(server, Set.of());
            RpgWorldView.go(context, server, connection, village.column(0, 10), village.yaw(180));
            context.waitTicks(25);
            context.takeScreenshot("hubview-02-found");
            found(server, Set.of("forest_village"));
            RpgWorldView.go(context, server, connection, town.column(0, 34), town.yaw(180));
            stone(context, server, town.column(0, 20));
            RpgWorldView.shot(context, connection, "hubview-03-kingdom");
            RpgWorldView.go(context, server, connection, town.column(0, 24), town.yaw(180));
            context.waitTicks(80);
            found(server, Set.of("forest_village", "kingdom"));
            RpgWorldView.go(context, server, connection, town.column(0, 23), town.yaw(180));
            context.waitTicks(10);
            use(context);
            context.waitFor(c -> c.gui.screen() instanceof WaypointScreen);
            context.waitTicks(5);
            context.takeScreenshot("hubview-04-window");
            ScreenClicks.click(context, "숲속 마을");
            context.waitFor(c -> c.gui.screen() == null, 200);
            BlockPos arrived = village.column(0, 1);
            context.waitFor(c -> Math.hypot(c.player.getX() - arrived.getX() - 0.5, c.player.getZ() - arrived.getZ() - 0.5) < 1.5, CHUNK_TIMEOUT);
            RpgWorldView.shot(context, connection, "hubview-05-arrived");
            // And back, the way a player would: turn around and touch it.
            server.runOnServer(s -> RpgWorldView.command(s, "execute as @a at @s run tp @s ~ ~ ~ " + village.yaw(0) + " 0"));
            context.waitTicks(10);
            use(context);
            context.waitFor(c -> c.gui.screen() instanceof WaypointScreen);
            ScreenClicks.click(context, "왕국");
            BlockPos back = town.column(0, 18);
            context.waitFor(c -> Math.hypot(c.player.getX() - back.getX() - 0.5, c.player.getZ() - back.getZ() - 0.5) < 1.5, CHUNK_TIMEOUT);
            RpgWorldView.shot(context, connection, "hubview-06-back");
            fall(context, server, connection, village);
            RpgWorldView.go(context, server, connection, town.column(3, 22), town.yaw(-90));
            context.waitTicks(50);
            RpgWorldView.shot(context, connection, "hubview-07-banker");
            use(context);
            context.waitFor(c -> c.gui.screen() instanceof DialogueScreen);
            context.waitTicks(10);
            context.takeScreenshot("hubview-08-talk");
            ScreenClicks.click(context, "환전할게요");
            context.waitFor(c -> c.gui.screen() instanceof ExchangeScreen);
            // The potion seller across from him is there once the sword has been worked on.
            context.setScreen(() -> null);
            RpgWorldView.go(context, server, connection, town.column(-2, 21), town.yaw(90));
            context.waitTicks(50);
            RpgWorldView.shot(context, connection, "hubview-09-no-seller-yet");
            server.runOnServer(s -> {
                RpgWorldView.command(s, "rpgmod unlock give @a weapon_smithed");
                RpgWorldView.command(s, "rpgmod money give @a gold 150");
            });
            context.waitTicks(80);
            RpgWorldView.shot(context, connection, "hubview-10-seller");
            use(context);
            context.waitFor(c -> c.gui.screen() instanceof DialogueScreen);
            context.waitTicks(10);
            context.takeScreenshot("hubview-11-seller-talk");
            ScreenClicks.click(context, "물약은 언제 마시면 좋나요?");
            // A click right after the page has turned is none.
            context.waitTicks(20);
            context.takeScreenshot("hubview-12-seller-answer");
            ScreenClicks.click(context, "물약을 살게요");
            context.waitFor(c -> c.gui.screen() instanceof ShopScreen);
            context.waitTicks(10);
            context.takeScreenshot("hubview-13-shop");
            ScreenClicks.click(context, "5개");
            context.waitTicks(10);
            context.takeScreenshot("hubview-14-bought");
            int left = server.computeOnServer(s -> PlayerProfiles.of(s).get(RpgWorldView.player(s).getUUID()).money("gold"));
            if (left != 50) throw new AssertionError("five potions leave 50 gold, not " + left);
            System.out.println("RPG_HUBVIEW_COMPLETE");
        }
    }

    /** Decision 0085: whoever falls out there wakes up by the nearest waypoint they have found, not where they began. */
    private static void fall(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection, PlaceLookup.Anchor village) {
        PlaceLookup.Anchor woods = server.computeOnServer(s -> new RpgWorld().anchor(s, "forest_hunting").orElseThrow());
        RpgWorldView.go(context, server, connection, woods.column(-20, 30), 0);
        server.runOnServer(s -> {
            RpgWorldView.player(s).setGameMode(GameType.SURVIVAL);
            RpgWorldView.command(s, "kill @a");
        });
        context.waitFor(c -> c.gui.screen() instanceof DeathScreen, 200);
        context.waitTicks(30);
        context.runOnClient(c -> c.player.respawn());
        context.waitFor(c -> c.gui.screen() == null && c.player.isAlive(), 200);
        BlockPos awake = village.column(0, 1);
        context.waitFor(c -> Math.hypot(c.player.getX() - awake.getX() - 0.5, c.player.getZ() - awake.getZ() - 0.5) < 1.5, CHUNK_TIMEOUT);
        RpgWorldView.shot(context, connection, "hubview-06-awake");
        server.runOnServer(s -> RpgWorldView.player(s).setGameMode(GameType.CREATIVE));
    }

    private static void use(ClientGameTestContext context) {
        context.getInput().pressKey(options -> options.keyUse);
    }

    /** Waits until the crystal is there, and that there is only one. Much else in a town is a display as well. */
    private static void stone(ClientGameTestContext context, TestDedicatedServerContext server, BlockPos column) {
        for (int i = 0; i < CHUNK_TIMEOUT / 20; i++) {
            context.waitTicks(20);
            int parts = server.computeOnServer(s -> {
                int count = 0;
                for (Entity entity : RpgWorldView.player(s).level().getAllEntities()) if (part(entity, column)) count++;
                return count;
            });
            if (parts == 5) {
                context.waitTicks(20);
                int seen = context.computeOnClient(c -> {
                    int drawn = 0;
                    for (Entity entity : c.level.entitiesForRendering()) {
                        if (part(entity, column) && ((Display.BlockDisplay) entity).blockRenderState() != null && !((Display.BlockDisplay) entity).blockRenderState().blockState().isAir()) drawn++;
                    }
                    return drawn;
                });
                if (seen != 5) throw new AssertionError("only " + seen + " of its blocks are drawn");
                return;
            }
            if (parts > 5) throw new AssertionError(parts + " blocks in one waypoint");
        }
        throw new AssertionError("there is no waypoint");
    }

    private static boolean part(Entity entity, BlockPos column) {
        return entity instanceof Display.BlockDisplay && !entity.isVehicle() && Math.hypot(entity.getX() - column.getX() - 0.5, entity.getZ() - column.getZ() - 0.5) < 2;
    }

    private static void found(TestDedicatedServerContext server, Set<String> expected) {
        Set<String> found = server.computeOnServer(s -> WaypointModule.waypoints().found(RpgWorldView.player(s)));
        if (!found.equals(expected)) throw new AssertionError("found should be " + expected + ", is " + found);
    }
}
