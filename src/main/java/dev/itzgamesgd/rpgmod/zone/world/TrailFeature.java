package dev.itzgamesgd.rpgmod.zone.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import dev.itzgamesgd.rpgmod.zone.layout.Border;
import dev.itzgamesgd.rpgmod.zone.layout.BorderStyle;
import dev.itzgamesgd.rpgmod.zone.layout.PlaceSlot;
import dev.itzgamesgd.rpgmod.zone.layout.RegionHit;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.layout.Trail;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.storage.TagValueInput;

/**
 * Draws the layout's trails (decision 0032): a dirt road that is dug into rises and banked over dips so that it climbs
 * gently, a plank bridge over water, a lantern every so often, and the signs the layout names. Runs once per chunk after the borders,
 * so rivers are there already, and before the trees, which find no soil on it. A second time, {@code clearing}, it runs
 * after the trees and cuts away the leaves that hang into the road, and fells what grew inside the places that are kept
 * open (decisions 0040 and 0053).
 */
public record TrailFeature(boolean clearing) implements Feature {
    public static final MapCodec<TrailFeature> CODEC = Codec.BOOL.fieldOf("clearing").xmap(TrailFeature::new, TrailFeature::clearing);

    /** Blocks beside the road over which it blends into the land. */
    private static final double SHOULDER = 4.0;
    /** Points of the way on each side that a height is averaged over. */
    private static final int SMOOTH = 5;
    /** Points of the way over which the road comes level with a place. */
    private static final int EASE = 14;
    private static final int LAMP_EVERY = 7;
    /** Free layers over the road, and how far past the chunk to cut: its trees reach that far into the next. */
    private static final int HEADROOM = 4;
    private static final int REACH = 8;
    /**
     * What is cut inside a place of a kind, as parts of its radius.
     *
     * @param wall how far the forest's own trees are felled: in a clearing up to where its wall of other trees ends
     * @param open how far their crowns are taken out as well
     */
    private record Cut(double wall, double open) {
    }

    private static final Map<String, Cut> CUTS = Map.of("clearing", new Cut(0.72, 0.44), "hunting", new Cut(0.94, 0.94));
    /** How far past the wall the wood of a felled tree is cut. */
    private static final double CUT_PAST = 1.5;
    private static final int CROWNS = 14;

    @Override
    public MapCodec<TrailFeature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        if (!(generator.getBiomeSource() instanceof RegionBiomeSource source)) return false;
        ChunkPos chunk = ChunkPos.containing(origin);
        boolean placed = clearing && open(level, source.layout(), chunk);
        for (Trail trail : source.layout().trails()) {
            if (trail.nearest(chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(), 22.0 + trail.width() / 2 + SHOULDER) == null) continue;
            Profile profile = new Profile(level, generator, source.layout(), trail);
            placed |= clearing ? clear(level, profile, source.layout(), trail, chunk) : draw(level, profile, source.layout(), trail, chunk);
        }
        return placed;
    }

    /** The height of the road along its way. Every chunk works out the same numbers from the untouched terrain. */
    private static final class Profile {
        private final WorldGenLevel level;
        private final ChunkGenerator generator;
        private final RegionLayout layout;
        private final Trail trail;
        private final Map<Integer, Integer> ground = new HashMap<>();
        private final Map<Integer, Double> road = new HashMap<>();

        Profile(WorldGenLevel level, ChunkGenerator generator, RegionLayout layout, Trail trail) {
            this.level = level;
            this.generator = generator;
            this.layout = layout;
            this.trail = trail;
        }

        private int ground(int point) {
            return ground.computeIfAbsent(Math.clamp(point, 0, trail.way().size() - 1), p -> {
                // What is built on a place stands level with the middle of it, also where the land at its rim is a little lower.
                RegionLayout.Point here = trail.way().get(p);
                RegionLayout.Point at = layout.placeAt(here.x(), here.z()).map(layout::centerOf).orElse(here);
                int height = generator.getBaseHeight(at.blockX(), at.blockZ(), Heightmap.Types.OCEAN_FLOOR_WG, level,
                        level.getLevel().getChunkSource().randomState());
                // A block above the water, so that a bridge clears it.
                return Math.max(height, generator.getSeaLevel() + 1);
            });
        }

        private double road(int point) {
            return road.computeIfAbsent(point, p -> {
                double sum = 0.0;
                double weights = 0.0;
                for (int i = -SMOOTH; i <= SMOOTH; i++) {
                    double weight = SMOOTH + 1 - Math.abs(i);
                    sum += ground(p + i) * weight;
                    weights += weight;
                }
                // Level with a place where it enters it, and easing into that on the way there.
                for (int off = 0; off < EASE; off++) {
                    for (int side : new int[] {p - off, p + off}) {
                        if (side < 0 || side >= trail.way().size() || !inPlace(side)) continue;
                        double t = (double) off / EASE;
                        t = t * t * (3.0 - 2.0 * t);
                        return ground(side) * (1.0 - t) + sum / weights * t;
                    }
                }
                return sum / weights;
            });
        }

        private boolean inPlace(int point) {
            RegionLayout.Point at = trail.way().get(point);
            return layout.placeAt(at.x(), at.z()).isPresent();
        }

        /** The first free layer over the road at a spot of the way. */
        int at(double along) {
            int point = (int) along;
            double t = along - point;
            return (int) Math.round(road(point) * (1.0 - t) + road(Math.min(point + 1, trail.way().size() - 1)) * t);
        }
    }

    private static boolean draw(WorldGenLevel level, Profile profile, RegionLayout layout, Trail trail, ChunkPos chunk) {
        double half = trail.width() / 2;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean placed = false;
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                Trail.Spot spot = trail.nearest(x + 0.5, z + 0.5, half + SHOULDER);
                if (spot == null) continue;
                int road = profile.at(spot.along());
                // The land as it was made: trees of a chunk that came first may already lean in here.
                int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
                boolean water = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) > floor || onRiver(layout, x, z);
                if (water) {
                    int bed = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
                    if (spot.distance() <= half + 1.0) placed |= bridge(level, pos, spot, half, x, z, road, bed);
                    continue;
                }
                boolean onRoad = spot.distance() <= half;
                int top = top(spot, half, road, floor);
                BlockState surface = level.getBlockState(pos.set(x, floor - 1, z));
                BlockState under = level.getBlockState(pos.set(x, floor - 2, z));
                for (int y = top; y < floor; y++) level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                for (int y = floor - 1; y < top - 1; y++) level.setBlock(pos.set(x, y, z), under.isAir() ? Blocks.DIRT.defaultBlockState() : under, 2);
                double grain = grain(x, z);
                // No soil on it, or trees would take root.
                boolean worn = onRoad || spot.distance() < half + 0.8 && grain < 0.5;
                if (worn) level.setBlock(pos.set(x, top - 1, z), tread(grain(z, x)), 2);
                else if (top != floor) level.setBlock(pos.set(x, top - 1, z), surface, 2);
                placed = true;
            }
        }
        for (int point = LAMP_EVERY; point < trail.way().size(); point += LAMP_EVERY) {
            int side = point / LAMP_EVERY % 2 == 0 ? 1 : -1;
            BlockPos foot = foot(level, profile, layout, trail, chunk, trail.beside(point, side * (half + 1.6)));
            if (foot == null) continue;
            level.setBlock(foot, Blocks.SPRUCE_FENCE.defaultBlockState(), 2);
            level.setBlock(foot.above(), Blocks.SPRUCE_FENCE.defaultBlockState(), 2);
            level.setBlock(foot.above(2), Blocks.LANTERN.defaultBlockState(), 2);
            placed = true;
        }
        for (Trail.Sign sign : trail.signs()) {
            // Between two lanterns, never in the place of one.
            int point = sign.point() % LAMP_EVERY == 0 ? sign.point() - 1 : sign.point();
            BlockPos foot = foot(level, profile, layout, trail, chunk, trail.beside(point, half + 1.6));
            if (foot == null) continue;
            signpost(level, foot, sign, trail.way().get(point - 1), trail.way().get(Math.min(point + 1, trail.way().size() - 1)));
            placed = true;
        }
        return placed;
    }

    /** The first free layer of a column: the road's on it, and beside it on the way back to the land's own. */
    private static int top(Trail.Spot spot, double half, int road, int floor) {
        double blend = spot.distance() <= half ? 1.0 : 1.0 - (spot.distance() - half) / SHOULDER;
        return (int) Math.round(floor + (road - floor) * blend);
    }

    private static boolean clear(WorldGenLevel level, Profile profile, RegionLayout layout, Trail trail, ChunkPos chunk) {
        double half = trail.width() / 2;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean placed = false;
        for (int x = chunk.getMinBlockX() - REACH; x <= chunk.getMaxBlockX() + REACH; x++) {
            for (int z = chunk.getMinBlockZ() - REACH; z <= chunk.getMaxBlockZ() + REACH; z++) {
                Trail.Spot spot = trail.nearest(x + 0.5, z + 0.5, half + 0.6);
                // Gates and fences are nobody's trees.
                if (spot == null || layout.placeAt(x + 0.5, z + 0.5).isPresent()) continue;
                int road = profile.at(spot.along());
                for (int y = road; y < road + HEADROOM; y++) {
                    BlockState state = level.getBlockState(pos.set(x, y, z));
                    if (state.is(BlockTags.LOGS) || mushroom(state)) {
                        // A tree may lean on the bridge or on the fence of a place.
                        fell(level, chunk, pos.immutable(), at -> layout.placeAt(at.getX() + 0.5, at.getZ() + 0.5).isEmpty());
                        placed = true;
                        continue;
                    }
                    if (!state.is(BlockTags.LEAVES) && !state.is(Blocks.VINE)) continue;
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                    placed = true;
                }
            }
        }
        return placed;
    }

    private static boolean mushroom(BlockState state) {
        return state.is(Blocks.RED_MUSHROOM_BLOCK) || state.is(Blocks.BROWN_MUSHROOM_BLOCK) || state.is(Blocks.MUSHROOM_STEM);
    }

    /**
     * Fells the forest's own trees that grew on the ground of a place that is kept open, and takes out their crowns. The
     * leaves its structure brought stay: those are persistent.
     */
    private static boolean open(WorldGenLevel level, RegionLayout layout, ChunkPos chunk) {
        boolean placed = false;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (PlaceSlot slot : layout.places()) {
            Cut cut = CUTS.get(slot.kind());
            if (cut == null) continue;
            RegionLayout.Point middle = layout.centerOf(slot);
            double wall = slot.radius() * cut.wall();
            if (Math.abs(chunk.getMiddleBlockX() - middle.x()) > wall + 8 + REACH || Math.abs(chunk.getMiddleBlockZ() - middle.z()) > wall + 8 + REACH) continue;
            // A chunk made later has trees that reach into those that were cleared before.
            for (int x = chunk.getMinBlockX() - REACH; x <= chunk.getMaxBlockX() + REACH; x++) {
                for (int z = chunk.getMinBlockZ() - REACH; z <= chunk.getMaxBlockZ() + REACH; z++) {
                    double away = Math.hypot(x + 0.5 - middle.x(), z + 0.5 - middle.z());
                    if (away > wall) continue;
                    int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
                    boolean inside = away <= slot.radius() * cut.open();
                    // A trunk stands on the ground, which a place may have raised; near the wall what is higher up reaches in from around.
                    for (int y = floor - 12; y <= floor + (inside ? CROWNS : 2); y++) {
                        BlockState state = level.getBlockState(pos.set(x, y, z));
                        if (!natural(state)) continue;
                        fell(level, chunk, pos.immutable(), at -> Math.hypot(at.getX() + 0.5 - middle.x(), at.getZ() + 0.5 - middle.z()) <= wall + CUT_PAST);
                        // A trunk turns the grass under it to dirt.
                        if (level.getBlockState(pos.set(x, y - 1, z)).is(Blocks.DIRT)) level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                        placed = true;
                    }
                    // The crowns of what is felled would hang in the air until they wither.
                    if (!inside) continue;
                    for (int y = floor; y <= floor + CROWNS; y++) {
                        BlockState leaf = level.getBlockState(pos.set(x, y, z));
                        // A bees' nest hung on the trunk.
                        if (leaf.is(BlockTags.LEAVES) && !leaf.getValueOrElse(LeavesBlock.PERSISTENT, false) || leaf.is(Blocks.BEE_NEST)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
        }
        return placed;
    }

    /** Wood of the forest's own trees. What lies in a clearing on purpose is of other wood. */
    private static boolean natural(BlockState state) {
        return state.is(Blocks.OAK_LOG) || state.is(Blocks.BIRCH_LOG) || mushroom(state);
    }

    /**
     * Takes out a tree or huge mushroom, all of its wood that {@code may} be cut and nothing built of another; the leaves
     * wither by themselves.
     */
    private static void fell(WorldGenLevel level, ChunkPos chunk, BlockPos trunk, Predicate<BlockPos> may) {
        BlockState first = level.getBlockState(trunk);
        Block wood = first.getBlock();
        Deque<BlockPos> next = new ArrayDeque<>(List.of(trunk));
        for (int cut = 0; !next.isEmpty() && cut < 200; ) {
            BlockPos at = next.poll();
            // No farther than the neighbouring chunks, which is as far as a feature may write.
            if (Math.abs((at.getX() >> 4) - chunk.x()) > 1 || Math.abs((at.getZ() >> 4) - chunk.z()) > 1) continue;
            BlockState here = level.getBlockState(at);
            if (!(mushroom(first) ? mushroom(here) : here.is(wood)) || !may.test(at)) continue;
            level.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
            cut++;
            // Nothing tells the leaves while the world is made; told once the chunk is there, they wither.
            for (Direction side : Direction.values()) {
                BlockPos leaf = at.relative(side);
                if (level.getBlockState(leaf).is(BlockTags.LEAVES)) level.getChunk(leaf.getX() >> 4, leaf.getZ() >> 4).markPosForPostProcessing(leaf);
            }
            for (BlockPos near : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) next.add(near.immutable());
        }
    }

    private static boolean onRiver(RegionLayout layout, int x, int z) {
        RegionHit hit = layout.at(x + 0.5, z + 0.5);
        return hit.onBorder() && hit.border() == Border.CENTER && hit.style().kind() == BorderStyle.Kind.RIVER;
    }

    private static BlockState tread(double grain) {
        return (grain < 0.8 ? Blocks.DIRT_PATH : grain < 0.95 ? Blocks.GRAVEL : Blocks.COBBLESTONE).defaultBlockState();
    }

    /** Planks at the height of the road, a rail on both sides, and posts down to the bed. */
    private static boolean bridge(WorldGenLevel level, BlockPos.MutableBlockPos pos, Trail.Spot spot, double half, int x, int z, int road, int floor) {
        if (road - 1 <= floor) return false;
        boolean rail = spot.distance() > half - 0.2;
        level.setBlock(pos.set(x, road - 1, z), (rail ? Blocks.STRIPPED_SPRUCE_LOG : Blocks.SPRUCE_PLANKS).defaultBlockState(), 2);
        if (!rail) return true;
        level.setBlock(pos.set(x, road, z), Blocks.SPRUCE_FENCE.defaultBlockState(), 2);
        // The game joins fences up once the chunks around are there.
        level.getChunk(x >> 4, z >> 4).markPosForPostProcessing(pos.immutable());
        if (spot.along() % 2.0 < 0.3) {
            for (int y = floor; y < road - 1; y++) level.setBlock(pos.set(x, y, z), Blocks.SPRUCE_LOG.defaultBlockState(), 2);
        }
        return true;
    }

    /** A sign that faces whoever comes from {@code from}. */
    private static void signpost(WorldGenLevel level, BlockPos foot, Trail.Sign sign, RegionLayout.Point from, RegionLayout.Point to) {
        double yaw = Math.toDegrees(Math.atan2(to.x() - from.x(), from.z() - to.z()));
        // On the ground, not on a post: a tree of the next chunk may still grow its leaves over it. Grass would hide it.
        for (BlockPos at : BlockPos.betweenClosed(foot.offset(-2, 0, -2), foot.offset(2, 1, 2))) {
            BlockState there = level.getBlockState(at);
            if (there.is(BlockTags.LEAVES) || there.canBeReplaced() && there.getFluidState().isEmpty()) level.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
        }
        level.setBlock(foot, Blocks.SPRUCE_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, Math.floorMod(Math.round(yaw / 22.5), 16)), 2);
        BlockEntity board = level.getBlockEntity(foot);
        if (board == null) return;
        ListTag lines = new ListTag();
        for (int i = 0; i < 4; i++) {
            CompoundTag line = new CompoundTag();
            if (i < 2) line.putString("translate", sign.text() + "." + i);
            else line.putString("text", "");
            lines.add(line);
        }
        CompoundTag front = new CompoundTag();
        front.put("messages", lines);
        // Light letters with a rim: dark ones cannot be read in passing.
        front.putString("color", "white");
        front.putBoolean("has_glowing_text", true);
        CompoundTag data = new CompoundTag();
        data.put("front_text", front);
        board.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data));
    }

    /** Where a post beside the road stands: its first free block, or null if it belongs to another chunk or has no room. */
    private static BlockPos foot(WorldGenLevel level, Profile profile, RegionLayout layout, Trail trail, ChunkPos chunk, RegionLayout.Point at) {
        int x = at.blockX();
        int z = at.blockZ();
        if (x >> 4 != chunk.x() || z >> 4 != chunk.z() || onRiver(layout, x, z)) return null;
        // Not in the road itself, where it bends back on this spot.
        if (trail.nearest(x + 0.5, z + 0.5, trail.width() / 2 + 1.0) != null) return null;
        // Towns have their own.
        if (layout.placeAt(x, z).isPresent()) return null;
        int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
        if (level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) > floor) return null;
        // On the bank as it is now, not on the land that was there before.
        Trail.Spot spot = trail.nearest(x + 0.5, z + 0.5, trail.width() / 2 + SHOULDER);
        int top = spot == null ? floor : top(spot, trail.width() / 2, profile.at(spot.along()), floor);
        return new BlockPos(x, top, z);
    }

    /** An even random number from 0 to 1 that belongs to the column. */
    private static double grain(int x, int z) {
        long h = (x * 341873128712L + z * 132897987541L) * 0x9E3779B97F4A7C15L;
        return ((h ^ h >>> 29) >>> 20 & 0xFFFFFF) / (double) 0xFFFFFF;
    }
}
