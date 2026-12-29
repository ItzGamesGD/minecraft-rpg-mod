package dev.itzgamesgd.rpgmod.zone.structure;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.zone.layout.PlaceSlot;
import dev.itzgamesgd.rpgmod.zone.layout.RegionHit;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.world.RegionBiomeSource;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A structure of the RPG world (decision 0015), written as data: which templates it is made of and where it may stand.
 * With a {@code place} it is built once, on that place slot of the region layout, turned the way the slot
 * faces; a place too wide for one structure is built by several, each {@code offset} from its middle in the structure's
 * own plan (x, z), since the game cuts off what lies more than 128 blocks from where a structure begins. Without one it is scattered over its {@code regions} by a structure set, on ground that is flat enough and
 * clear of borders, places with their levelled ground, landmarks and the sight of a quiet trail (decision 0079). It never generates in a world without a region layout.
 */
public final class SiteStructure extends Structure {
    /** A template and the position of its low corner, seen from the middle of the structure's ground layer. */
    public record Part(Identifier template, Vec3i offset) {
        static final Codec<Part> CODEC = RecordCodecBuilder.create(i -> i.group(
                        Identifier.CODEC.fieldOf("template").forGetter(Part::template),
                        Vec3i.CODEC.fieldOf("offset").forGetter(Part::offset))
                .apply(i, Part::new));
    }

    /** One block under each column that touches the ground; it is carried down until it meets something solid. */
    public record Foundation(Part part, Block block) {
        static final Codec<Foundation> CODEC = RecordCodecBuilder.create(i -> i.group(
                        Identifier.CODEC.fieldOf("template").forGetter(f -> f.part().template()),
                        Vec3i.CODEC.fieldOf("offset").forGetter(f -> f.part().offset()),
                        BuiltInRegistries.BLOCK.byNameCodec().fieldOf("block").forGetter(Foundation::block))
                .apply(i, (template, offset, block) -> new Foundation(new Part(template, offset), block)));
    }

    public static final MapCodec<SiteStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                    settingsCodec(i),
                    Codec.STRING.listOf(1, 64).fieldOf("regions").forGetter(SiteStructure::regions),
                    Codec.STRING.optionalFieldOf("place").forGetter(SiteStructure::place),
                    Codec.INT.listOf(2, 2).optionalFieldOf("offset", List.of(0, 0)).forGetter(SiteStructure::offset),
                    ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("max_slope", 7).forGetter(SiteStructure::maxSlope),
                    Vec3i.CODEC.fieldOf("min").forGetter(SiteStructure::min),
                    Vec3i.CODEC.fieldOf("size").forGetter(SiteStructure::size),
                    Part.CODEC.listOf(1, 256).fieldOf("parts").forGetter(SiteStructure::parts),
                    Foundation.CODEC.fieldOf("foundation").forGetter(SiteStructure::foundation))
            .apply(i, SiteStructure::new));

    /** Blocks kept free between a scattered structure and a border, place or landmark. */
    private static final int CLEARANCE = 8;
    /** How far from the middle of its chunk a scattered structure may move to find level ground. */
    private static final int SEARCH = 24;

    private static final Logger LOGGER = LoggerFactory.getLogger(RpgIds.MOD_ID + "/zone");

    private static StructureType<SiteStructure> type;

    private final List<String> regions;
    private final Optional<String> place;
    private final List<Integer> offset;
    private final int maxSlope;
    private final Vec3i min;
    private final Vec3i size;
    private final List<Part> parts;
    private final Foundation foundation;

    public SiteStructure(StructureSettings settings, List<String> regions, Optional<String> place, List<Integer> offset, int maxSlope, Vec3i min, Vec3i size,
                         List<Part> parts, Foundation foundation) {
        super(settings);
        this.regions = List.copyOf(regions);
        this.place = place;
        this.offset = List.copyOf(offset);
        this.maxSlope = maxSlope;
        this.min = min;
        this.size = size;
        this.parts = List.copyOf(parts);
        this.foundation = foundation;
    }

    public static void register() {
        type = Registry.register(BuiltInRegistries.STRUCTURE_TYPE, RpgIds.id("site"), () -> CODEC);
        SitePiece.register();
        Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT, RpgIds.id("every_chunk"), EveryChunkPlacement.CODEC);
    }

    public List<String> regions() {
        return regions;
    }

    public Optional<String> place() {
        return place;
    }

    /** Where its middle is, seen from the middle of its place, before it is turned: x and z. */
    public List<Integer> offset() {
        return offset;
    }

    /** Where its middle is, seen from the middle of its place turned that way. */
    public BlockPos fromMiddle(Rotation rotation) {
        return new BlockPos(offset.get(0), 0, offset.get(1)).rotate(rotation);
    }

    public int maxSlope() {
        return maxSlope;
    }

    public Vec3i min() {
        return min;
    }

    public Vec3i size() {
        return size;
    }

    public List<Part> parts() {
        return parts;
    }

    public Foundation foundation() {
        return foundation;
    }

    /** The places that the structures of these sets are built on. A place that is not among them is only reserved. */
    public static Set<String> placesBuiltBy(Stream<? extends Holder<StructureSet>> sets) {
        return sets.flatMap(set -> set.value().structures().stream())
                .flatMap(entry -> entry.structure().value() instanceof SiteStructure site ? site.place().stream() : Stream.empty())
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Blocks from the middle to the furthest side. */
    public int reach() {
        int x = Math.max(-min.getX(), min.getX() + size.getX() - 1);
        int z = Math.max(-min.getZ(), min.getZ() + size.getZ() - 1);
        return Math.max(x, z);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        if (!(context.biomeSource() instanceof RegionBiomeSource source)) return Optional.empty();
        RegionLayout layout = source.layout();
        return place.isPresent() ? atPlace(context, layout, place.get()) : scattered(context, layout);
    }

    private Optional<GenerationStub> atPlace(GenerationContext context, RegionLayout layout, String id) {
        PlaceSlot slot = layout.places().stream().filter(p -> p.id().equals(id)).findFirst().orElse(null);
        if (slot == null) return Optional.empty();
        RegionLayout.Point c = layout.centerOf(slot);
        Rotation rotation = Rotation.values()[layout.quarterTurns(slot)];
        BlockPos middle = fromMiddle(rotation).offset(c.blockX(), 0, c.blockZ());
        if (middle.getX() >> 4 != context.chunkPos().x() || middle.getZ() >> 4 != context.chunkPos().z()) return Optional.empty();
        if (!fits(slot, rotation)) {
            LOGGER.error("The structure for place {} is wider than the place (radius {}) and is not built", id, slot.radius());
            return Optional.empty();
        }
        // Every part of a place stands as high as its middle.
        return stub(context, middle.atY(ground(context, c.blockX(), c.blockZ())), rotation);
    }

    /** Whether the structure, turned that way, stays within the radius of the place on all four sides. */
    private boolean fits(PlaceSlot slot, Rotation rotation) {
        BoundingBox box = SitePiece.box(this, fromMiddle(rotation), rotation);
        return Math.max(Math.max(-box.minX(), box.maxX()), Math.max(-box.minZ(), box.maxZ())) <= slot.radius();
    }

    /** Takes the first spot around the middle of the chunk that will do, so that hilly regions are not left empty. */
    private Optional<GenerationStub> scattered(GenerationContext context, RegionLayout layout) {
        int x = context.chunkPos().getMiddleBlockX();
        int z = context.chunkPos().getMiddleBlockZ();
        for (int i = 0; i <= 8; i++) {
            RegionLayout.Point step = RegionLayout.polar(i * 45.0, i == 0 ? 0.0 : SEARCH);
            Optional<BlockPos> middle = levelSpot(context, layout, x + step.blockX(), z + step.blockZ());
            if (middle.isPresent()) return stub(context, middle.get(), Rotation.getRandom(context.random()));
        }
        return Optional.empty();
    }

    /** The middle of the structure's ground if it can stand at this column: its own region, clear, level and dry. */
    private Optional<BlockPos> levelSpot(GenerationContext context, RegionLayout layout, int x, int z) {
        RegionHit hit = layout.at(x, z);
        if (!hit.inside() || !regions.contains(hit.region()) || layout.clearAt(x, z) < reach() + CLEARANCE || layout.quietAt(x, z, reach())) return Optional.empty();
        // The middle, and eight points on each of two circles.
        int[] heights = new int[17];
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (int i = 0; i < heights.length; i++) {
            double distance = i == 0 ? 0.0 : reach() * (i % 2 == 0 ? 0.9 : 0.5);
            RegionLayout.Point p = RegionLayout.polar(i * 22.5, distance);
            heights[i] = ground(context, x + p.blockX(), z + p.blockZ());
            low = Math.min(low, heights[i]);
            high = Math.max(high, heights[i]);
            if (low < context.chunkGenerator().getSeaLevel() - 1 || high - low > maxSlope) return Optional.empty();
        }
        Arrays.sort(heights);
        return Optional.of(new BlockPos(x, heights[heights.length / 2], z));
    }

    /** The highest solid block of a column. */
    private static int ground(GenerationContext context, int x, int z) {
        return context.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState()) - 1;
    }

    private Optional<GenerationStub> stub(GenerationContext context, BlockPos middle, Rotation rotation) {
        Supplier<Identifier> id = () -> context.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(this);
        return Optional.of(new GenerationStub(middle, builder -> builder.addPiece(new SitePiece(id.get(), this, middle, rotation))));
    }

    @Override
    public StructureType<?> type() {
        return type;
    }
}
