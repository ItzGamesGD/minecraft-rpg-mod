package dev.itzgamesgd.rpgmod.zone.world;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Fells trees while the world is made. A tree goes as a whole or stays as a whole (decision 0064). */
public final class Trees {
    private Trees() {
    }

    static boolean mushroom(BlockState state) {
        return state.is(Blocks.RED_MUSHROOM_BLOCK) || state.is(Blocks.BROWN_MUSHROOM_BLOCK) || state.is(Blocks.MUSHROOM_STEM);
    }

    /** No farther than the neighbouring chunks, which is as far as a feature may write. */
    private static boolean near(ChunkPos chunk, BlockPos at) {
        return Math.abs((at.getX() >> 4) - chunk.x()) <= 1 && Math.abs((at.getZ() >> 4) - chunk.z()) <= 1;
    }

    /** Takes out a tree or huge mushroom: all of its wood that {@code may} be cut, nothing built of another, and the leaves only it held. */
    public static void fell(WorldGenLevel level, ChunkPos chunk, BlockPos trunk, Predicate<BlockPos> may) {
        BlockState first = level.getBlockState(trunk);
        Block wood = first.getBlock();
        List<BlockPos> cut = new ArrayList<>();
        Deque<BlockPos> next = new ArrayDeque<>(List.of(trunk));
        while (!next.isEmpty() && cut.size() < 200) {
            BlockPos at = next.poll();
            if (!near(chunk, at)) continue;
            BlockState here = level.getBlockState(at);
            if (!(mushroom(first) ? mushroom(here) : here.is(wood)) || !may.test(at)) continue;
            level.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
            cut.add(at);
            for (BlockPos near : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) next.add(near.immutable());
        }
        // A trunk turns the grass under it to dirt.
        for (BlockPos at : cut) {
            if (level.getBlockState(at.below()).is(Blocks.DIRT)) level.setBlock(at.below(), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
        }
        if (!mushroom(first)) wither(level, chunk, cut);
    }

    /** A leaf in the way: fells the trees that hold it. One that nothing may be done about is only cut off. */
    public static void unhang(WorldGenLevel level, ChunkPos chunk, BlockPos leaf, Predicate<BlockPos> may) {
        for (int trees = 0; trees < 6 && level.getBlockState(leaf).is(BlockTags.LEAVES); trees++) {
            BlockPos trunk = null;
            for (BlockPos at : leaves(level, chunk, List.of(leaf)).keySet()) {
                for (Direction side : Direction.values()) {
                    BlockPos beside = at.relative(side);
                    if (trunk == null && near(chunk, beside) && level.getBlockState(beside).is(BlockTags.LOGS) && may.test(beside)) trunk = beside;
                }
                if (trunk != null) break;
            }
            if (trunk == null) break;
            fell(level, chunk, trunk, may);
        }
        if (!level.getBlockState(leaf).isAir()) level.setBlock(leaf, Blocks.AIR.defaultBlockState(), 2);
    }

    /** The leaves of a tree that wood at these spots can hold, nearest first, with how far each is from it. */
    private static Map<BlockPos, Integer> leaves(WorldGenLevel level, ChunkPos chunk, Collection<BlockPos> wood) {
        Map<BlockPos, Integer> away = new LinkedHashMap<>();
        Deque<BlockPos> next = new ArrayDeque<>();
        for (BlockPos at : wood) {
            // A leaf to begin with counts as the first of them.
            boolean leaf = grown(level.getBlockState(at));
            if (away.putIfAbsent(at, leaf ? 1 : 0) == null) next.add(at);
        }
        while (!next.isEmpty()) {
            BlockPos at = next.poll();
            int far = away.get(at);
            if (far >= LeavesBlock.DECAY_DISTANCE - 1) continue;
            for (Direction side : Direction.values()) {
                BlockPos leaf = at.relative(side);
                if (away.containsKey(leaf) || !near(chunk, leaf) || !grown(level.getBlockState(leaf))) continue;
                away.put(leaf, far + 1);
                next.add(leaf);
            }
        }
        return away;
    }

    private static boolean grown(BlockState state) {
        return state.is(BlockTags.LEAVES) && !state.getValueOrElse(LeavesBlock.PERSISTENT, false);
    }

    /**
     * Takes out the crown of the wood that was cut: every leaf that was nearer to it than to other wood. In a dense
     * forest the crowns touch, so the game would keep most of them in the air, on the trees beside.
     */
    private static void wither(WorldGenLevel level, ChunkPos chunk, List<BlockPos> cut) {
        Map<BlockPos, Integer> hung = leaves(level, chunk, cut);
        Map<BlockPos, Integer> held = held(level, chunk, hung.keySet());
        hung.forEach((leaf, away) -> {
            if (away < held.getOrDefault(leaf, Integer.MAX_VALUE)) take(level, chunk, leaf);
        });
        // Others may have hung on the rest only by those.
        Map<BlockPos, Integer> still = held(level, chunk, hung.keySet());
        for (BlockPos leaf : hung.keySet()) {
            if (!still.containsKey(leaf)) take(level, chunk, leaf);
            // How far it is from its wood has changed; told once the chunk is there, it works that out.
            else if (grown(level.getBlockState(leaf))) level.getChunk(leaf).markPosForPostProcessing(leaf);
        }
    }

    /** Which of these leaves, and of those around them, there is still wood for, and how far it is. */
    private static Map<BlockPos, Integer> held(WorldGenLevel level, ChunkPos chunk, Collection<BlockPos> hung) {
        Set<BlockPos> wood = new LinkedHashSet<>();
        for (BlockPos leaf : leaves(level, chunk, hung).keySet()) {
            for (Direction side : Direction.values()) {
                BlockPos beside = leaf.relative(side);
                if (near(chunk, beside) && level.getBlockState(beside).is(BlockTags.LOGS)) wood.add(beside);
            }
        }
        return leaves(level, chunk, wood);
    }

    /** A leaf, and the vines and nests that hung on it. */
    private static void take(WorldGenLevel level, ChunkPos chunk, BlockPos leaf) {
        if (grown(level.getBlockState(leaf))) level.setBlock(leaf, Blocks.AIR.defaultBlockState(), 2);
        for (Direction side : Direction.values()) {
            BlockPos beside = leaf.relative(side);
            if (!near(chunk, beside)) continue;
            for (BlockState on = level.getBlockState(beside); on.is(Blocks.VINE) || on.is(Blocks.BEE_NEST); on = level.getBlockState(beside)) {
                level.setBlock(beside, Blocks.AIR.defaultBlockState(), 2);
                beside = beside.below();
            }
        }
    }
}
