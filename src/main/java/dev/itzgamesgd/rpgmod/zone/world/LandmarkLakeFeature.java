package dev.itzgamesgd.rpgmod.zone.world;

import com.mojang.serialization.MapCodec;
import dev.itzgamesgd.rpgmod.zone.layout.Landmark;
import dev.itzgamesgd.rpgmod.zone.layout.LavaFlow;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;

/**
 * Fills the lakes of landmarks (decision 0014): lava in the volcano's crater, water in the winter lake, which the
 * snow step at the end of generation then freezes. Then pours the volcano's flows and lights its vents (decision 0015). Runs once per chunk at the raw generation step and does nothing in
 * a world whose biome source is not {@link RegionBiomeSource}.
 */
public record LandmarkLakeFeature() implements Feature {
    public static final MapCodec<LandmarkLakeFeature> CODEC = MapCodec.unit(LandmarkLakeFeature::new);

    /** Blocks of dark rock on each side of a flow. */
    private static final double BANK = 6.0;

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
            RegionLayout.Point center = source.layout().centerOf(landmark);
            if (landmark.lake() != null) placed |= fill(level, chunk, center, landmark.lake());
            if (!landmark.flows().isEmpty()) placed |= pour(level, chunk, center, landmark);
            for (Landmark.Vent vent : landmark.vents()) placed |= smoke(level, chunk, center, landmark, vent);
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

    /** Paints the landmark's flows onto its slopes: lava that crusts over on its way down, or old rock, between dark banks. */
    private static boolean pour(WorldGenLevel level, ChunkPos chunk, RegionLayout.Point center, Landmark landmark) {
        if (Math.hypot(chunk.getMiddleBlockX() - center.x(), chunk.getMiddleBlockZ() - center.z()) > landmark.radius() + 24) return false;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean placed = false;
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                double dx = x + 0.5 - center.x();
                double dz = z + 0.5 - center.z();
                LavaFlow flow = landmark.nearestFlow(dx, dz);
                double distance = flow.distance(dx, dz, landmark.radius());
                if (distance > BANK) continue;
                int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                if (!level.getBlockState(pos.set(x, top + 1, z)).isAir()) continue;
                double grain = grain(x, z);
                level.setBlock(pos.set(x, top, z), flowBlock(flow, distance, flow.progress(dx, dz, landmark.radius()), grain, x, z), 2);
                placed = true;
            }
        }
        return placed;
    }

    private static BlockState flowBlock(LavaFlow flow, double distance, double progress, double grain, int x, int z) {
        BlockState block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(flow.block())).defaultBlockState();
        boolean lava = !block.getFluidState().isEmpty();
        if (distance > 0.0) {
            if (lava && distance < 2.0 && grain < 0.65) return Blocks.MAGMA_BLOCK.defaultBlockState();
            // The bank thins out into the slope.
            return (grain * BANK < distance ? Blocks.BASALT : Blocks.BLACKSTONE).defaultBlockState();
        }
        if (!lava) {
            if (grain < 0.02) return Blocks.MAGMA_BLOCK.defaultBlockState();
            return grain < 0.6 ? block : grain < 0.85 ? Blocks.SMOOTH_BASALT.defaultBlockState() : Blocks.COBBLED_DEEPSLATE.defaultBlockState();
        }
        // Rafts of crust, three or four blocks wide, that close up towards the tip.
        double raft = 0.65 * grain(Math.floorDiv(x + z / 3, 4), Math.floorDiv(z - x / 3, 4)) + 0.35 * grain;
        double crust = Math.clamp((progress - 0.45) * 1.2, 0.0, 0.6);
        if (raft >= crust) return block;
        return (grain < 0.35 ? Blocks.MAGMA_BLOCK : grain < 0.7 ? Blocks.BLACKSTONE : Blocks.BASALT).defaultBlockState();
    }

    /** An even random number from 0 to 1 that belongs to the column. */
    private static double grain(int x, int z) {
        long h = (x * 341873128712L + z * 132897987541L) * 0x9E3779B97F4A7C15L;
        return ((h ^ h >>> 29) >>> 20 & 0xFFFFFF) / (double) 0xFFFFFF;
    }

    /** A lit campfire sunk into hot rock: its smoke is seen from afar. */
    private static boolean smoke(WorldGenLevel level, ChunkPos chunk, RegionLayout.Point center, Landmark landmark, Landmark.Vent vent) {
        RegionLayout.Point o = RegionLayout.polar(vent.angle(), vent.at() * landmark.radius());
        int cx = (int) Math.floor(center.x() + o.x());
        int cz = (int) Math.floor(center.z() + o.z());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean placed = false;
        for (int x = Math.max(cx - 2, chunk.getMinBlockX()); x <= Math.min(cx + 2, chunk.getMaxBlockX()); x++) {
            for (int z = Math.max(cz - 2, chunk.getMinBlockZ()); z <= Math.min(cz + 2, chunk.getMaxBlockZ()); z++) {
                double off = Math.hypot(x - cx, z - cz);
                if (off > 2.3) continue;
                int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                BlockState state = off == 0.0
                        ? Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true).setValue(CampfireBlock.SIGNAL_FIRE, true)
                        : (off < 1.5 || grain(x, z) < 0.4 ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE).defaultBlockState();
                level.setBlock(pos.set(x, top, z), state, 2);
                placed = true;
            }
        }
        return placed;
    }
}
