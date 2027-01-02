package dev.itzgamesgd.rpgmod.gametest.npc;

import com.mojang.blaze3d.platform.InputConstants;
import dev.itzgamesgd.rpgmod.combat.moves.MoveLessons;
import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.gametest.QuestSkips;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.quest.Quests;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.layout.Trail;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Decision 0034 in a real new 'RPG' world: the objective on the screen, the signs on the road, dodge and parry still
 * closed in the village (decision 0111), and what the guard says then. Opt-in with {@code -Drpgmod.guideview=true}.
 */
public final class GuideViewClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.guideview")) {
            System.out.println("RPG_GUIDEVIEW_SKIPPED (set -Drpgmod.guideview=true to run)");
            return;
        }
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "peaceful");
             TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(8));
            server.runOnServer(s -> {
                RpgWorldView.command(s, "time set 2000");
                RpgWorldView.command(s, "weather clear");
                RpgWorldView.command(s, "execute as @a run rpgmod class choose swordsman");
                RpgWorldView.player(s).setGameMode(GameType.SURVIVAL);
            });
            context.waitTicks(40);
            expect(server, 0, false);
            RpgWorldView.shot(context, connection, "guideview-01-start");
            context.getInput().pressKey(InputConstants.KEY_LALT);
            context.waitTicks(4);
            context.takeScreenshot("guideview-02-locked");

            RegionLayout layout = server.computeOnServer(s -> RpgWorld.layout(s).orElseThrow());
            Trail road = layout.trails().getFirst();
            int shot = 3;
            for (Trail.Sign sign : road.signs()) {
                BlockPos board = server.computeOnServer(s -> signNear(s.overworld(), road, sign));
                if (board == null) throw new AssertionError("no sign " + sign);
                float yaw = server.computeOnServer(s -> s.overworld().getBlockState(board).getValue(StandingSignBlock.ROTATION) * 22.5F);
                // In front of it, as someone coming up the road.
                server.runOnServer(s -> {
                    ServerPlayer player = RpgWorldView.player(s);
                    double x = board.getX() + 0.5 - 3.5 * Math.sin(Math.toRadians(yaw));
                    double z = board.getZ() + 0.5 + 3.5 * Math.cos(Math.toRadians(yaw));
                    int ground = s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
                    float pitch = (float) Math.toDegrees(Math.atan2(ground + 1.62 - board.getY() - 0.8, 3.5));
                    player.teleportTo(s.overworld(), x, ground, z, Set.of(), yaw + 180, pitch, true);
                });
                connection.waitForClientboundPackets();
                RpgWorldView.shot(context, connection, "guideview-%02d-sign".formatted(shot++));
            }

            PlaceLookup.Anchor village = server.computeOnServer(s -> new RpgWorld().anchor(s, "forest_village").orElseThrow());
            RpgWorldView.go(server, connection, village.column(-3, 88), 0, village.yaw(180), -6);
            RpgWorldView.shot(context, connection, "guideview-%02d-smoke".formatted(shot++));
            RpgWorldView.go(server, connection, village.column(0, 70), 0, village.yaw(180), 2);
            // The road there with the young man is RoadViewClientTest's.
            server.runOnServer(s -> QuestSkips.to(RpgWorldView.player(s), "first_road", 3));
            context.waitTicks(30);
            // Since the first fight on the road (decision 0058).
            expect(server, 3, false);
            RpgWorldView.shot(context, connection, "guideview-%02d-before".formatted(shot++));
            // In on foot, as a player would.
            context.getInput().holdKey(o -> o.keyUp);
            context.waitTicks(50);
            context.getInput().releaseKey(o -> o.keyUp);
            context.waitTicks(16);
            expect(server, 4, false);
            context.takeScreenshot("guideview-%02d-inside".formatted(shot++));

            RpgWorldView.go(server, connection, village.column(3, 57), 0, village.yaw(180), 4);
            context.waitTicks(120);
            RpgWorldView.shot(context, connection, "guideview-%02d-guard".formatted(shot++));
            context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
            context.waitFor(c -> c.gui.screen() != null);
            context.waitTicks(40);
            context.takeScreenshot("guideview-%02d-talk".formatted(shot++));
            ScreenClicks.click(context, "고블린은 어떻게 상대해야 하나요?");
            context.waitTicks(100);
            context.takeScreenshot("guideview-%02d-lesson".formatted(shot++));
            // Decision 0111: before the knight has taught them, the guard only says to back off.
            if (server.computeOnServer(s -> PlayerProfiles.of(s).get(RpgWorldView.player(s).getUUID()).unlocks().contains(MoveLessons.LESSON))) {
                throw new AssertionError("there is no lesson before the moves are open");
            }
            System.out.println("RPG_GUIDEVIEW_COMPLETE signs " + road.signs().size());
        }
    }

    private static void expect(TestDedicatedServerContext server, int stage, boolean unlocked) {
        String found = server.computeOnServer(s -> {
            ServerPlayer player = RpgWorldView.player(s);
            return QuestModule.quests().current(player).map(Quests.Current::index).orElse(-1) + " "
                    + PlayerProfiles.of(s).get(player.getUUID()).unlocks().contains(MoveLessons.MOVES);
        });
        if (!found.equals(stage + " " + unlocked)) throw new AssertionError("expected " + stage + " " + unlocked + ", got " + found);
    }

    private static BlockPos signNear(net.minecraft.server.level.ServerLevel level, Trail road, Trail.Sign sign) {
        RegionLayout.Point p = road.way().get(sign.point());
        BlockPos middle = BlockPos.containing(p.x(), 0, p.z());
        level.getChunk(middle.getX() >> 4, middle.getZ() >> 4);
        for (BlockPos at : BlockPos.betweenClosed(middle.offset(-8, 40, -8), middle.offset(8, 140, 8))) {
            if (level.getBlockEntity(at) instanceof SignBlockEntity board
                    && board.getText(SignTextSlot.FRONT).getMessages(false).getFirst().equals(Component.translatable(sign.text() + ".0"))) return at.immutable();
        }
        return null;
    }
}
