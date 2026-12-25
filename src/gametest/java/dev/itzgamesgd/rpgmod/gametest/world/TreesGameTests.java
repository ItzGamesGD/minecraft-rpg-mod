package dev.itzgamesgd.rpgmod.gametest.world;

import dev.itzgamesgd.rpgmod.zone.world.Trees;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;

/** Decision 0064: a tree in the way of a road goes as a whole, and the one beside it stays as a whole. */
public final class TreesGameTests {
    private static final int TRUNK = 5;

    /** An oak as the game grows them, with every corner. */
    private static Set<BlockPos> plant(ServerLevel level, BlockPos root) {
        Set<BlockPos> tree = new HashSet<>();
        for (int up = 0; up < TRUNK; up++) tree.add(root.above(up));
        tree.forEach(at -> level.setBlock(at, Blocks.OAK_LOG.defaultBlockState(), 2));
        for (int up = TRUNK - 2; up <= TRUNK + 1; up++) {
            int wide = up < TRUNK ? 2 : 1;
            for (BlockPos at : BlockPos.betweenClosed(root.offset(-wide, up, -wide), root.offset(wide, up, wide))) {
                if (!level.getBlockState(at).isAir()) continue;
                level.setBlock(at, Blocks.OAK_LEAVES.defaultBlockState(), 2);
                tree.add(at.immutable());
            }
        }
        return tree;
    }

    private static long left(ServerLevel level, Set<BlockPos> tree) {
        return tree.stream().filter(at -> level.getBlockState(at).is(BlockTags.LEAVES) || level.getBlockState(at).is(BlockTags.LOGS)).count();
    }

    private static void clean(ServerLevel level, List<Set<BlockPos>> trees) {
        trees.forEach(tree -> tree.forEach(at -> level.setBlock(at, Blocks.AIR.defaultBlockState(), 2)));
    }

    /** Their crowns touch, so the leaves of one could hang on the other. */
    @GameTest
    public void aTreeInTheWayGoesAsAWholeAndItsNeighbourStays(GameTestHelper ctx) {
        ServerLevel level = ctx.getLevel();
        BlockPos root = ctx.absolutePos(new BlockPos(0, 20, 0));
        ChunkPos chunk = ChunkPos.containing(root);
        for (boolean trunk : new boolean[] {true, false}) {
            Set<BlockPos> kept = plant(level, root.east(5));
            Set<BlockPos> felled = plant(level, root);
            if (trunk) Trees.fell(level, chunk, root.above(), at -> true);
            else Trees.unhang(level, chunk, root.offset(-2, TRUNK - 2, 0), at -> true);
            long rest = left(level, felled);
            long whole = left(level, kept);
            clean(level, List.of(kept, felled));
            ctx.assertTrue(rest == 0, (trunk ? "its trunk" : "a leaf of it") + " was in the way, and " + rest + " of " + felled.size() + " blocks are left");
            ctx.assertTrue(whole == kept.size(), "of the one beside it " + whole + " of " + kept.size() + " are left");
        }
        ctx.succeed();
    }

    /** What may not be cut, a tree that belongs to a place, only loses what hangs into the way. */
    @GameTest
    public void aTreeThatMayNotBeCutLosesOneLeaf(GameTestHelper ctx) {
        ServerLevel level = ctx.getLevel();
        BlockPos root = ctx.absolutePos(new BlockPos(0, 40, 0));
        Set<BlockPos> tree = plant(level, root);
        Trees.unhang(level, ChunkPos.containing(root), root.offset(-2, TRUNK - 2, 0), at -> false);
        long rest = left(level, tree);
        clean(level, List.of(tree));
        ctx.assertTrue(rest == tree.size() - 1, rest + " of " + tree.size() + " are left");
        ctx.succeed();
    }
}
