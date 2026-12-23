package dev.itzgamesgd.rpgmod.zone.world;

import com.mojang.serialization.MapCodec;
import dev.itzgamesgd.rpgmod.zone.layout.Border;
import dev.itzgamesgd.rpgmod.zone.layout.BorderStyle;
import dev.itzgamesgd.rpgmod.zone.layout.RegionHit;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;

/**
 * Makes region borders visible in the terrain (decision 0013): a stone ridge on a ridge border, a channel of water
 * down to sea level on a river border. Runs once per chunk at the raw generation step, before lakes, trees and
 * plants. It does nothing in a world whose biome source is not {@link RegionBiomeSource}. Gray box: plain stone,
 * no shaping beyond a cosine profile across the border.
 */
public record RegionBorderFeature() implements Feature {
    public static final MapCodec<RegionBorderFeature> CODEC = MapCodec.unit(RegionBorderFeature::new);

    @Override
    public MapCodec<RegionBorderFeature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        if (!(generator.getBiomeSource() instanceof RegionBiomeSource source)) return false;
        RegionLayout layout = source.layout();
        ChunkPos chunk = ChunkPos.containing(origin);
        int sea = generator.getSeaLevel();
        int maxY = level.getMaxY();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean placed = false;
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                RegionHit hit = layout.at(x + 0.5, z + 0.5);
                if (!hit.onBorder()) continue;
                BorderStyle style = hit.style();
                double weight = style.weight(hit.borderDistance());
                int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
                if (style.kind() == BorderStyle.Kind.RIDGE) {
                    int peak = Math.min(maxY, Math.max(floor, sea) + (int) Math.round(style.size() * weight));
                    BlockState stone = hit.border() == Border.EDGE ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.STONE.defaultBlockState();
                    for (int y = floor; y < peak; y++) {
                        level.setBlock(pos.set(x, y, z), stone, 2);
                    }
                    placed |= peak > floor;
                } else if (style.kind() == BorderStyle.Kind.RIVER) {
                    int bottom = sea - Math.max(1, (int) Math.round(style.size() * weight));
                    // Up to sea level even where the ground is lower: a hollow just below sea level can be dry.
                    int surface = Math.clamp(level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z), sea, maxY);
                    for (int y = Math.min(floor, bottom); y < surface; y++) {
                        level.setBlock(pos.set(x, y, z), y < sea ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
                    }
                    if (floor > bottom) level.setBlock(pos.set(x, bottom - 1, z), Blocks.GRAVEL.defaultBlockState(), 2);
                    placed = true;
                }
            }
        }
        return placed;
    }
}
