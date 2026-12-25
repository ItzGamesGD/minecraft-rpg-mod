package dev.itzgamesgd.rpgmod.gametest.npc;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/** Decision 0074: the windows of chests and the crafting table, opened with a real click. Opt-in with {@code -Drpgmod.containerview=true}. */
public final class ContainerViewClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("rpgmod.containerview")) {
            System.out.println("RPG_CONTAINERVIEW_SKIPPED (set -Drpgmod.containerview=true to run)");
            return;
        }
        RpgWorldView.korean(context);
        try (TestDedicatedServerContext server = RpgWorldView.create(context, "normal"); TestDedicatedServerConnection connection = server.connect()) {
            context.waitFor(c -> c.player != null && c.level != null);
            context.runOnClient(c -> c.options.renderDistance().set(6));
            run(server, "time set 6000", "execute as @a run rpgmod class choose swordsman", "execute at @p run fill ~-4 ~ ~-3 ~4 ~4 ~6 minecraft:air",
                    "execute as @p at @s run tp @s ~ ~ ~ 0 25", "give @p minecraft:oak_planks 40", "give @p minecraft:stick 9", "give @p minecraft:iron_ingot 30",
                    "execute at @p run setblock ~ ~ ~2 minecraft:chest[facing=north]", "execute at @p run item replace block ~ ~ ~2 container.0 with minecraft:potion",
                    "execute at @p run item replace block ~ ~ ~2 container.13 with minecraft:diamond 12", "execute at @p run item replace block ~ ~ ~2 container.26 with minecraft:emerald 64");
            RpgWorldView.shot(context, connection, "containerview-00-start");
            context.getInput().pressKey(options -> options.keyUse);
            context.waitFor(c -> c.gui.screen() instanceof ContainerScreen);
            shot(context, "chest");
            stand(server, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE, ChestType.LEFT), Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE, ChestType.RIGHT));
            run(server, "execute at @p positioned ~ ~0.5 ~ run item replace block ~1 ~ ~2 container.26 with minecraft:emerald 64", "execute at @p positioned ~ ~0.5 ~ run item replace block ~1 ~ ~2 container.0 with minecraft:apple 3");
            context.waitTicks(10);
            context.getInput().pressKey(options -> options.keyUse);
            context.waitFor(c -> c.gui.screen() instanceof ContainerScreen);
            if (context.computeOnClient(c -> ((ContainerScreen) c.gui.screen()).getMenu().getRowCount()) != 6) throw new AssertionError("a large chest has six rows");
            shot(context, "large-chest");
            stand(server, Blocks.CRAFTING_TABLE.defaultBlockState(), Blocks.AIR.defaultBlockState());
            context.waitTicks(10);
            context.getInput().pressKey(options -> options.keyUse);
            context.waitFor(c -> c.gui.screen() instanceof CraftingScreen);
            if (context.computeOnClient(c -> c.gui.screen().children().stream().anyMatch(ImageButton.class::isInstance))) throw new AssertionError("the recipe book is still there");
            shot(context, "crafting-table");
            System.out.println("RPG_CONTAINERVIEW_COMPLETE");
        }
    }

    /** In front of the player and to the left of that, without either changing the other. */
    private static void stand(TestDedicatedServerContext server, BlockState here, BlockState beside) {
        server.runOnServer(s -> {
            // Whoever stands on a path stands a little lower than the block.
            BlockPos at = BlockPos.containing(RpgWorldView.player(s).position().add(0, 0.5, 2));
            for (BlockPos each : new BlockPos[] {at, at.east()}) s.overworld().removeBlock(each, false);
            s.overworld().setBlock(at, here, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            s.overworld().setBlock(at.east(), beside, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        });
    }

    private static void shot(ClientGameTestContext context, String what) {
        context.waitTicks(8);
        context.runOnClient(c -> c.gui.toastManager().clear());
        context.takeScreenshot("containerview-" + what);
        context.runOnClient(c -> c.player.closeContainer());
        context.waitTicks(20);
    }

    private static void run(TestDedicatedServerContext server, String... commands) {
        server.runOnServer(s -> {
            for (String command : commands) RpgWorldView.command(s, command);
        });
    }
}
