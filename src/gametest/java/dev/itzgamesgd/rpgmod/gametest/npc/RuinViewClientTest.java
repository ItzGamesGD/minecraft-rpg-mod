package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.client.npc.DialogueScreen;
import dev.itzgamesgd.rpgmod.client.quest.ObjectiveHud;
import dev.itzgamesgd.rpgmod.client.quest.RequestScreen;
import dev.itzgamesgd.rpgmod.client.ui.NoticeHud;
import dev.itzgamesgd.rpgmod.client.zone.DungeonScreen;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import dev.itzgamesgd.rpgmod.zone.ZoneModule;
import dev.itzgamesgd.rpgmod.zone.dungeon.DungeonRun;
import dev.itzgamesgd.rpgmod.zone.dungeon.Dungeons;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/**
 * Decision 0094, as a player sees it. Runs only with {@code -Drpgmod.ruinview=true}. {@code -Drpgmod.ruinview.part=request}
 * shows the guild's board and where it leads, {@code road} goes down the road from the mage tower to the temple and up to the gate, {@code rooms} through the five rooms.
 */
public final class RuinViewClientTest implements FabricClientGameTest {
    private static final String ROAD = "temple_road";

    private ClientGameTestContext context;
    private TestDedicatedServerContext server;
    private TestDedicatedServerConnection connection;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.ruinview")) {
            System.out.println("RPG_RUINVIEW_SKIPPED (set -Drpgmod.ruinview=true to run)");
            return;
        }
        this.context = context;
        String part = System.getProperty("rpgmod.ruinview.part", "");
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext started = RpgWorldView.create(context, "normal");
             TestDedicatedServerConnection joined = started.connect()) {
            server = started;
            connection = joined;
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(part.equals("rooms") ? 6 : 10));
            server.runOnServer(s -> {
                for (String command : new String[] {"time set 6000", "weather clear", "execute as @a run rpgmod class choose swordsman", "rpgmod moves unlock @a[limit=1]"}) RpgWorldView.command(s, command);
                for (int i = 0; i < 150; i++) RpgWorldView.command(s, "rpgmod quest skip @p");
                RpgWorldView.player(s).setGameMode(part.equals("rooms") ? GameType.SURVIVAL : GameType.CREATIVE);
                RpgWorldView.player(s).getAbilities().invulnerable = true;
                RpgWorldView.player(s).onUpdateAbilities();
            });
            context.waitTicks(60);
            if (part.isEmpty() || part.equals("request")) request();
            if (part.isEmpty() || part.equals("road")) road();
            if (part.isEmpty() || part.equals("rooms")) rooms();
            System.out.println("RPG_RUINVIEW_COMPLETE");
        }
    }

    private BlockPos column(int at, int side) {
        return server.computeOnServer(s -> new RpgWorld().column(s, ROAD, at, side).orElseThrow());
    }

    /** Decision 0095: what the board says of the ruin, and where the arrow leads somebody who has never been there. */
    private void request() {
        PlaceLookup.Anchor town = server.computeOnServer(s -> new RpgWorld().anchor(s, "plains_town").orElseThrow());
        RpgWorldView.go(context, server, connection, town.column(-23, 24), town.yaw(90));
        context.waitTicks(40);
        clean();
        context.getInput().pressKey(options -> options.keyUse);
        context.waitFor(c -> c.gui.screen() instanceof DialogueScreen);
        context.waitTicks(40);
        ScreenClicks.click(context, "의뢰를 볼게요");
        context.waitFor(c -> c.gui.screen() instanceof RequestScreen);
        context.waitTicks(5);
        context.takeScreenshot("request-board");
        server.runOnServer(s -> {
            if (!QuestModule.quests().requests().take(RpgWorldView.player(s), "old_ruin")) throw new AssertionError("it is not on the board");
        });
        context.setScreen(() -> null);
        led("kingdom", town.column(-15, 25), column(0, 0));
        led("fork", column(2, 0), column(48, 0));
        led("half", column(200, 0), column(240, 0));
        PlaceLookup.Anchor temple = server.computeOnServer(s -> new RpgWorld().anchor(s, "forest_boss").orElseThrow());
        led("temple", temple.column(0, 50), temple.column(0, -9));
    }

    /** Whoever stands here is shown the way there. */
    private void led(String name, BlockPos here, BlockPos there) {
        RpgWorldView.go(server, connection, here, 0, (float) Math.toDegrees(Math.atan2(here.getX() - there.getX(), there.getZ() - here.getZ())), 2);
        context.waitTicks(25);
        clean();
        RpgWorldView.shot(context, connection, "request-" + name);
        String shown = context.computeOnClient(c -> ObjectiveHud.INSTANCE.shown().map(view -> view.x() + " " + view.z()).orElse("nothing"));
        if (!shown.equals(there.getX() + " " + there.getZ())) throw new AssertionError(name + ": led to " + shown + " instead of " + there + " from " + here);
    }

    /** What one sees going down the road, looking the way it goes, and then at the temple and into its arena. */
    private void road() {
        for (int at : new int[] {4, 56, 104, 158, 200, 250, 296, 342, 380, 430}) {
            BlockPos here = column(at, 0), on = column(at + 12, 0);
            RpgWorldView.go(server, connection, here, 0, (float) Math.toDegrees(Math.atan2(here.getX() - on.getX(), on.getZ() - here.getZ())), 2);
            clean();
            RpgWorldView.shot(context, connection, "road-%04d".formatted(at));
        }
        PlaceLookup.Anchor temple = server.computeOnServer(s -> new RpgWorld().anchor(s, "forest_boss").orElseThrow());
        int[][] looks = {{0, 58, 180}, {12, 58, 160}, {0, 43, 180}, {0, 10, 180}, {0, -4, 180}};
        for (int i = 0; i < looks.length; i++) {
            RpgWorldView.go(server, connection, temple.column(looks[i][0], looks[i][1]), 0, temple.yaw(looks[i][2]), 0);
            context.waitTicks(i == 0 ? 90 : 20);
            clean();
            RpgWorldView.shot(context, connection, "temple-" + i);
        }
        RpgWorldView.go(server, connection, temple.column(0, -7), 0, temple.yaw(180), 0);
        context.waitTicks(10);
        context.getInput().pressKey(options -> options.keyUse);
        context.waitFor(c -> c.gui.screen() instanceof DungeonScreen);
        context.waitTicks(5);
        picture("temple-window");
        ScreenClicks.click(context, "들어가기");
        context.waitFor(c -> c.gui.screen() == null && c.level.dimension() == Dungeons.DIMENSION, RpgWorldView.CHUNK_TIMEOUT);
    }

    private void rooms() {
        server.runOnServer(s -> {
            if (ZoneModule.dungeons().run(RpgWorldView.player(s)).isPresent()) return;
            Dungeons.Outcome outcome = ZoneModule.dungeons().enter(RpgWorldView.player(s), "old_ruin", false);
            if (outcome != Dungeons.Outcome.DONE) throw new AssertionError("nobody gets in: " + outcome);
        });
        context.waitFor(c -> c.level.dimension() == Dungeons.DIMENSION, RpgWorldView.CHUNK_TIMEOUT);
        context.waitTicks(20);
        shot("room-1");
        stand(0, 0, -6, 0);
        shot("room-1-back");
        stand(1, 0, 9, 180);
        context.waitTicks(8);
        shot("room-2-goblins");
        slay();
        context.waitTicks(8);
        shot("room-2-keeper");
        slay();
        stand(1, 6, 0, 90);
        shot("room-2-wall");
        stand(1, 0, -8, 180);
        shot("room-2-door");
        stand(2, 0, 9, 180);
        for (int i = 0; i < 4; i++) {
            context.waitTicks(i == 0 ? 6 : 20);
            picture("room-3-light-" + i);
        }
        shot("room-3");
        // One after the other with the hand; the first one is a wrong one now and then, which the pictures show too.
        for (int i = 0; i < 2; i++) {
            int which = i;
            stand(2, i == 0 ? -4 : 4, -3, 180);
            context.waitTicks(4);
            context.getInput().pressKey(options -> options.keyUse);
            context.waitTicks(10);
            picture("room-3-touched-" + which);
            context.waitTicks(16);
            picture("room-3-touched-after-" + which);
        }
        slay();
        context.waitTicks(8);
        stand(2, 0, 9, 180);
        shot("room-3-keepers");
        slay();
        stand(3, 0, 16, 180);
        for (int i = 0; i < 8; i++) {
            context.waitTicks(i == 0 ? 10 : 7);
            picture("room-4-" + i);
        }
        stand(3, 0, -12, 180);
        context.waitTicks(6);
        picture("room-4-end");
        context.getInput().pressKey(options -> options.keyAttack);
        context.waitTicks(10);
        picture("room-4-solved");
        boolean solved = server.computeOnServer(s -> run(RpgWorldView.player(s)).room() == 4);
        if (!solved) throw new AssertionError("a blow does not wake the stone at the end");
        stand(4, 0, 14, 180);
        shot("room-5");
        context.waitTicks(20);
        slay();
        context.waitTicks(30);
        shot("room-5-won");
        if (!server.computeOnServer(s -> run(RpgWorldView.player(s)).won())) throw new AssertionError("it is not cleared");
        stand(4, 0, -4, 180);
        shot("room-5-root");
    }

    private void shot(String name) {
        clean();
        RpgWorldView.shot(context, connection, name);
    }

    private void picture(String name) {
        clean();
        context.takeScreenshot(name);
    }

    /** What the story passed over has brought would cover most of it. */
    private void clean() {
        context.runOnClient(c -> {
            c.gui.toastManager().clear();
            NoticeHud.INSTANCE.show(Optional.empty());
        });
        context.waitTicks(1);
    }

    private static DungeonRun run(ServerPlayer player) {
        return ZoneModule.dungeons().run(player).orElseThrow();
    }

    private void stand(int room, int dx, int dz, float yaw) {
        server.runOnServer(s -> {
            ServerPlayer player = RpgWorldView.player(s);
            BlockPos at = run(player).middle(room).offset(dx, 0, dz);
            player.teleportTo(player.level(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), yaw, 0, true);
        });
        context.waitTicks(4);
    }

    /** Waits for whom it brings out, and lets them all fall; or solves what there is to solve. */
    private void slay() {
        for (int i = 0; i < 20 && server.computeOnServer(s -> run(RpgWorldView.player(s)).mobs().isEmpty()); i++) context.waitTicks(2);
        server.runOnServer(s -> run(RpgWorldView.player(s)).slay(RpgWorldView.player(s).level()));
        context.waitTicks(4);
    }
}
