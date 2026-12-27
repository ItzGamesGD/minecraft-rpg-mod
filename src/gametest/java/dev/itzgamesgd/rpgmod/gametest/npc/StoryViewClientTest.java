package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.client.quest.StoryScreen;
import dev.itzgamesgd.rpgmod.gametest.ui.ScreenClicks;
import dev.itzgamesgd.rpgmod.quest.QuestModule;
import dev.itzgamesgd.rpgmod.quest.Quests;
import dev.itzgamesgd.rpgmod.zone.RpgWorld;
import dev.itzgamesgd.rpgmod.zone.structure.SiteStructure;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

/**
 * Decision 0080, as whoever tests the story sees it: the window, going to every part of the story, and what is saved.
 * Also counts what stands along the first road (decision 0079). Runs only with {@code -Drpgmod.storyview=true}.
 */
public final class StoryViewClientTest implements FabricClientGameTest {
    /** How each quest begins. */
    private record Part(String quest, int stage) {
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.storyview")) {
            System.out.println("RPG_STORYVIEW_SKIPPED (set -Drpgmod.storyview=true to run)");
            return;
        }
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "normal"); TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(6));
            server.runOnServer(s -> {
                for (String command : new String[] {"time set 6000", "weather clear", "gamerule spawn_mobs false", "execute as @a run rpgmod class choose swordsman", "op " + player(s).getScoreboardName()}) RpgWorldView.command(s, command);
                player(s).setGameMode(GameType.SURVIVAL);
            });
            System.out.println("RPG_STORYVIEW along the road stand " + server.computeOnServer(StoryViewClientTest::along));
            context.waitTicks(60);
            open(context, server);
            context.takeScreenshot("storyview-01-window");
            ScreenClicks.click(context, "돌을 사는 사람");
            context.waitTicks(5);
            context.takeScreenshot("storyview-02-other-quest");
            ScreenClicks.click(context, "3. 거래 현장 덮치기");
            context.waitFor(c -> c.gui.screen() == null);
            context.waitTicks(60);
            context.takeScreenshot("storyview-03-there");
            if (!at(server).equals("stone_buyer 2")) throw new AssertionError("they are at " + at(server));
            Vec3 where = server.computeOnServer(s -> player(s).position());
            open(context, server);
            ScreenClicks.click(context, "저장", 0);
            context.waitTicks(10);
            context.takeScreenshot("storyview-04-saved");
            context.setScreen(() -> null);

            int shot = 5;
            List<Part> parts = server.computeOnServer(s -> QuestModule.quests().menu().view(player(s)).quests().stream()
                    .flatMap(quest -> IntStream.range(0, quest.stages().size()).mapToObj(stage -> new Part(quest.id(), stage))).toList());
            for (Part part : parts) {
                server.runOnServer(s -> RpgWorldView.command(s, "execute as @a run rpgmod story " + part.quest() + " " + (part.stage() + 1)));
                context.waitTicks(part.stage() == 0 ? 60 : 30);
                System.out.println("RPG_STORYVIEW " + part.quest() + " " + (part.stage() + 1) + ": " + server.computeOnServer(StoryViewClientTest::stands));
                if (!at(server).equals(part.quest() + " " + part.stage())) throw new AssertionError("they are at " + at(server) + " and not at " + part);
                if (part.stage() == 0) context.takeScreenshot("storyview-%02d-%s".formatted(shot++, part.quest()));
            }
            open(context, server);
            ScreenClicks.click(context, "불러오기", 0);
            context.waitFor(c -> c.gui.screen() == null);
            context.waitTicks(60);
            context.takeScreenshot("storyview-%02d-loaded".formatted(shot));
            if (!at(server).equals("stone_buyer 2") || server.computeOnServer(s -> player(s).position().distanceTo(where)) > 1) throw new AssertionError("they are not back but at " + at(server));
            System.out.println("RPG_STORYVIEW_COMPLETE");
        }
    }

    private static ServerPlayer player(MinecraftServer s) {
        return RpgWorldView.player(s);
    }

    private static void open(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runOnServer(s -> RpgWorldView.command(s, "execute as @a run rpgmod story"));
        context.waitFor(c -> c.gui.screen() instanceof StoryScreen);
        context.waitTicks(5);
    }

    private static String at(TestDedicatedServerContext server) {
        return server.computeOnServer(s -> QuestModule.quests().current(player(s)).map(now -> now.quest().getPath() + " " + now.index()).orElse(""));
    }

    /** Where they stand, and what is wrong with it. */
    private static String stands(MinecraftServer s) {
        ServerPlayer player = player(s);
        ServerLevel level = player.level();
        if (!level.noCollision(player)) throw new AssertionError("they are in a wall at " + player.blockPosition());
        if (!player.onGround()) throw new AssertionError("they do not stand on anything at " + player.blockPosition());
        if (player.isInWater() || player.isInLava()) throw new AssertionError("they are in water at " + player.blockPosition());
        Quests.Current now = QuestModule.quests().current(player).orElseThrow();
        return player.blockPosition().toShortString() + (level.canSeeSky(player.blockPosition().above()) ? "" : " under a roof") + ", on " + level.getBlockState(player.getOnPos()).getBlock().getName().getString()
                + ", " + player.getHealth() + " of " + player.getMaxHealth() + " health, for " + now.stage().target();
    }

    /** Every building of the mod within 160 blocks of the first road, from the world as it is generated. */
    private static String along(MinecraftServer s) {
        ServerLevel level = s.overworld();
        Set<Long> chunks = new TreeSet<>();
        for (int at = 0; ; at += 16) {
            BlockPos road = new RpgWorld().column(s, "forest_road", at, 0).orElse(null);
            if (road == null) break;
            for (int x = -144; x <= 144; x += 16) for (int z = -144; z <= 144; z += 16) if (Math.hypot(x, z) <= 144) chunks.add(ChunkPos.pack(road.offset(x, 0, z)));
        }
        Set<String> found = new TreeSet<>();
        for (long chunk : chunks) {
            level.getChunk(ChunkPos.getX(chunk), ChunkPos.getZ(chunk), ChunkStatus.STRUCTURE_STARTS).getAllStarts().forEach((structure, start) -> {
                if (start.isValid() && structure instanceof SiteStructure) found.add(level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(structure) + " at " + start.getBoundingBox().getCenter().toShortString());
            });
        }
        return found.size() + " of " + chunks.size() + " chunks: " + found;
    }
}
