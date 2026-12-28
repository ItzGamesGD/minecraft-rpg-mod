package dev.itzgamesgd.rpgmod.gametest.npc;

import dev.itzgamesgd.rpgmod.combat.classes.ClassChoice;
import dev.itzgamesgd.rpgmod.combat.classes.ClassSelection;
import dev.itzgamesgd.rpgmod.core.item.ItemMarks;
import dev.itzgamesgd.rpgmod.core.profile.PlayerProfiles;
import dev.itzgamesgd.rpgmod.npc.NpcModule;
import dev.itzgamesgd.rpgmod.npc.Npcs;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Decision 0026: the smith on a real server. */
public final class NpcGameTests {
    private static final String SMITH = "royal_smith";
    /** The answer "I lost my sword" in dialogues/royal_smith.json. */
    private static final int LOST = 2;

    private static int smiths(GameTestHelper ctx, BlockPos at) {
        return ctx.getLevel().getEntitiesOfClass(Mannequin.class, new AABB(at).inflate(3),
                m -> Npcs.idOf(m).filter(SMITH::equals).isPresent()).size();
    }

    private static int swords(ServerPlayer player) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (ItemMarks.classWeapon(player.getInventory().getItem(slot)).isPresent()) count++;
        }
        return count;
    }

    private static void ask(ServerPlayer player, int option) {
        NpcModule.npcs().ask(player, SMITH, option);
    }

    private static void remove(GameTestHelper ctx, BlockPos at) {
        ctx.getLevel().getEntitiesOfClass(Mannequin.class, new AABB(at).inflate(3)).forEach(Mannequin::discard);
    }

    /** A swordsman two blocks from where the tests put the smith. */
    private static ServerPlayer player(GameTestHelper ctx) {
        ServerPlayer player = ctx.makeMockServerPlayerInLevel();
        player.getInventory().clearContent();
        PlayerProfiles.of(ctx.getLevel().getServer()).reset(player.getUUID());
        BlockPos at = ctx.absolutePos(new BlockPos(1, 2, 1));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 2.5);
        ClassSelection.give(player, ClassSelection.current().choice()
                .choose(ctx.getLevel().getServer(), player.getUUID(), "swordsman").kit());
        return player;
    }

    @GameTest
    public void thereIsOneSmithHoweverOftenItIsChecked(GameTestHelper ctx) {
        BlockPos at = ctx.absolutePos(new BlockPos(1, 2, 1));
        NpcModule.npcs().ensure(ctx.getLevel(), SMITH, at, 0);
        NpcModule.npcs().ensure(ctx.getLevel(), SMITH, at, 0);
        ctx.assertTrue(smiths(ctx, at) == 1, "one smith, got " + smiths(ctx, at));
        NpcModule.npcs().spawn(ctx.getLevel(), SMITH, at, 0);
        NpcModule.npcs().ensure(ctx.getLevel(), SMITH, at, 0);
        ctx.runAfterDelay(2, () -> {
            ctx.assertTrue(smiths(ctx, at) == 1, "the extra one should be gone, got " + smiths(ctx, at));
            remove(ctx, at);
            ctx.succeed();
        });
    }

    /** Decision 0085: grass grows where it likes, and a click that ends there would never reach him. */
    @GameTest
    public void whoeverStandsInTheGrassCanBeTalkedWith(GameTestHelper ctx) {
        ServerPlayer player = player(ctx);
        BlockPos at = ctx.absolutePos(new BlockPos(1, 2, 1)), between = at.south();
        ctx.getLevel().setBlockAndUpdate(between.below(), Blocks.GRASS_BLOCK.defaultBlockState());
        ctx.getLevel().setBlockAndUpdate(between, Blocks.SHORT_GRASS.defaultBlockState());
        var figure = NpcModule.npcs().spawn(ctx.getLevel(), SMITH, at, 0).orElseThrow();
        BlockHitResult knees = ctx.getLevel().clip(new ClipContext(player.getEyePosition(), figure.position().add(0, 0.5, 0.3), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        ctx.assertTrue(knees.getType() == HitResult.Type.BLOCK && knees.getBlockPos().equals(between), "a look at his knees meets the grass, not " + knees.getBlockPos());
        ctx.assertTrue(click(player, knees), "the click goes on to him");
        // Not past him, and not through a wall.
        BlockHitResult sky = new BlockHitResult(player.getEyePosition().add(0, 0.5, -0.5), Direction.SOUTH, between, false);
        ctx.assertTrue(!click(player, sky), "nobody is up there");
        ctx.getLevel().setBlockAndUpdate(between, Blocks.STONE.defaultBlockState());
        ctx.assertTrue(!click(player, new BlockHitResult(knees.getLocation(), Direction.SOUTH, between, false)), "a wall is no plant");
        ctx.getLevel().setBlockAndUpdate(between.south().below(), Blocks.GRASS_BLOCK.defaultBlockState());
        ctx.getLevel().setBlockAndUpdate(between.south(), Blocks.SHORT_GRASS.defaultBlockState());
        ctx.assertTrue(!click(player, new BlockHitResult(knees.getLocation(), Direction.SOUTH, between.south(), false)), "he is behind a wall");
        figure.discard();
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    private static boolean click(ServerPlayer player, BlockHitResult hit) {
        return UseBlockCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, hit).consumesAction();
    }

    @GameTest
    public void aLostSwordComesBackOnlyNextToTheSmith(GameTestHelper ctx) {
        ServerPlayer player = player(ctx);
        BlockPos at = ctx.absolutePos(new BlockPos(1, 2, 1));
        var figure = NpcModule.npcs().spawn(ctx.getLevel(), SMITH, at, 0).orElseThrow();
        ask(player, LOST);
        ctx.assertTrue(swords(player) == 1, "someone who has the sword gets no second one");
        player.getInventory().clearContent();
        player.snapTo(at.getX() + 40, at.getY(), at.getZ());
        ask(player, LOST);
        ctx.assertTrue(swords(player) == 0, "from far away nothing happens");
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 2.5);
        ask(player, LOST);
        ctx.assertTrue(swords(player) == 1, "next to the smith the sword comes back, got " + swords(player));
        figure.discard();
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }

    @GameTest
    public void aSwordForAFullInventoryWaitsForItsOwner(GameTestHelper ctx) {
        ServerPlayer player = player(ctx);
        ServerPlayer other = ctx.makeMockServerPlayerInLevel();
        other.getInventory().clearContent();
        // Mock players start in creative mode, where a full inventory swallows what does not fit.
        player.setGameMode(GameType.SURVIVAL);
        other.setGameMode(GameType.SURVIVAL);
        for (int slot = 0; slot < 36; slot++) player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
        BlockPos at = ctx.absolutePos(new BlockPos(1, 2, 1));
        var figure = NpcModule.npcs().spawn(ctx.getLevel(), SMITH, at, 0).orElseThrow();
        ask(player, LOST);
        ItemEntity sword = ctx.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(8),
                e -> ItemMarks.classWeapon(e.getItem()).isPresent()).stream().findFirst().orElse(null);
        ctx.assertTrue(sword != null, "with no room the sword should lie on the ground");
        ctx.assertTrue(sword.getAge() < 0, "it must not vanish with time");
        sword.setNoPickUpDelay();
        sword.playerTouch(other);
        ctx.assertTrue(swords(other) == 0 && !sword.isRemoved(), "nobody else may pick it up");
        player.getInventory().setItem(5, ItemStack.EMPTY);
        sword.playerTouch(player);
        ctx.assertTrue(swords(player) == 1, "its owner picks it up");
        figure.discard();
        ctx.getLevel().getServer().getPlayerList().remove(other);
        ctx.getLevel().getServer().getPlayerList().remove(player);
        ctx.succeed();
    }
}
