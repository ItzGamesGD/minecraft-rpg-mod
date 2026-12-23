package dev.itzgamesgd.rpgmod.zone.world;

import com.mojang.serialization.MapCodec;
import dev.itzgamesgd.rpgmod.zone.layout.Landmark;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;

/**
 * Fills the lakes of landmarks (decision 0014): lava in the volcano's crater, water in the winter lake, which the
 * snow step at the end of generation then freezes. Runs once per chunk at the raw generation step and does nothing in
 * a world whose biome source is not {@link RegionBiomeSource}.
 */
public record LandmarkLakeFeature() implements Feature {
    public static final MapCodec<LandmarkLakeFeature> CODEC = MapCodec.unit(LandmarkLakeFeature::new);

    @Override
    public MapCodec<LandmarkLakeFeature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        if (!(generator.getBiomeSource() instanceof RegionBiomeSource source)) return false;
        ChunkPos chunk = ChunkPos.containing(origin);
        boolean placed = false;
        for (Landmark landmark : source.layout().landmarks()) {
            if (landmark.lake() != null) placed |= fill(level, chunk, source.layout().centerOf(landmark), landmark.lake());
        }
        return placed;
    }

    private static boolean fill(WorldGenLevel level, ChunkPos chunk, RegionLayout.Point center, Landmark.Lake lake) {
        double nearX = Math.max(chunk.getMinBlockX(), Math.min(center.x(), chunk.getMaxBlockX()));
        double nearZ = Math.max(chunk.getMinBlockZ(), Math.min(center.z(), chunk.getMaxBlockZ()));
        if (Math.hypot(nearX - center.x(), nearZ - center.z()) > lake.radius() + 1) return false;
        BlockState state = BuiltInRegistries.BLOCK.getValue(Identifier.parse(lake.block())).defaultBlockState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean placed = false;
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                if (Math.hypot(x + 0.5 - center.x(), z + 0.5 - center.z()) > lake.radius()) continue;
                for (int y = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z); y < lake.level(); y++) {
                    level.setBlock(pos.set(x, y, z), state, 2);
                    placed = true;
                }
            }
        }
        return placed;
    }
}
