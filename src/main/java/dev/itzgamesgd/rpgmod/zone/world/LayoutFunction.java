package dev.itzgamesgd.rpgmod.zone.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.zone.layout.Border;
import dev.itzgamesgd.rpgmod.zone.layout.Landmark;
import dev.itzgamesgd.rpgmod.zone.layout.LavaFlow;
import dev.itzgamesgd.rpgmod.zone.layout.PlaceSlot;
import dev.itzgamesgd.rpgmod.zone.layout.RegionGeometry;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.layout.Slot;
import dev.itzgamesgd.rpgmod.zone.layout.SlotGround;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;

/**
 * Density functions that read the region layout (decision 0014), so terrain written in JSON follows the map when its
 * radius changes. In the data files they name a region, border or slot; {@link RegionTerrain} calls {@link #bind} to
 * write the numbers of the world's own layout into them. Only bound functions can be sampled.
 */
public sealed interface LayoutFunction extends DensityFunction {
    /** This function with the layout's coordinates, and the places whose ground is levelled, written in. Children are left alone. */
    DensityFunction bind(RegionLayout layout, List<PlaceSlot> levelled);

    static void register() {
        register("region_blend", RegionBlend.CODEC);
        register("map_edge_blend", MapEdgeBlend.CODEC);
        register("slot_distance", SlotDistance.CODEC);
        register("slot_flow", SlotFlow.CODEC);
        register("slot_ridges", SlotRidges.CODEC);
        register("border_distance", BorderDistance.CODEC);
        register("at_places", AtPlaces.CODEC);
    }

    private static void register(String name, MapCodec<? extends DensityFunction> codec) {
        Registry.register(BuiltInRegistries.DENSITY_FUNCTION_TYPE, RpgIds.id(name), codec);
    }

    private static <T> T bound(Optional<T> value) {
        return value.orElseThrow(() -> new IllegalStateException(
                "a region layout density function was sampled outside an rpgmod:regions generator"));
    }

    Codec<RegionGeometry> GEOMETRY_CODEC = RecordCodecBuilder.create(i -> i.group(
                    Codec.DOUBLE.fieldOf("radius").forGetter(RegionGeometry::radius),
                    Codec.DOUBLE.fieldOf("center_radius").forGetter(RegionGeometry::centerRadius),
                    Codec.DOUBLE.fieldOf("start_angle").forGetter(RegionGeometry::startAngle),
                    Codec.STRING.fieldOf("center").forGetter(RegionGeometry::center),
                    Codec.STRING.listOf().fieldOf("ring").forGetter(RegionGeometry::ring))
            .apply(i, RegionGeometry::new));

    Codec<Border> BORDER_CODEC = Codec.STRING.xmap(s -> Border.valueOf(s.toUpperCase(Locale.ROOT)),
            b -> b.name().toLowerCase(Locale.ROOT));

    /** A value that depends only on the column. */
    interface ColumnSampler extends DensitySampler {
        float at(int blockX, int blockZ);

        @Override
        default float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
            return at(blockX, blockZ);
        }

        @Override
        default void sampleVolume(SamplerContext context, DensityBuffer output, DensityVolume volume) {
            int index = 0;
            for (int z = 0; z < volume.sizeZ(); z++) {
                for (int x = 0; x < volume.sizeX(); x++) {
                    output.setRange(index, volume.sizeY(), at(volume.blockX(x), volume.blockZ(z)));
                    index += volume.sizeY();
                }
            }
        }
    }

    /**
     * Each region's own function, faded into its neighbours within {@code width} blocks of a border line. Every region
     * needs an entry. Beyond the map edge the nearest region carries on.
     */
    record RegionBlend(Map<String, DensityFunction> regions, float width, Optional<RegionGeometry> geometry) implements LayoutFunction {
        static final MapCodec<RegionBlend> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                        Codec.unboundedMap(Codec.STRING, DensityFunction.CODEC).fieldOf("regions").forGetter(RegionBlend::regions),
                        Codec.floatRange(1.0F, 4096.0F).fieldOf("width").forGetter(RegionBlend::width),
                        GEOMETRY_CODEC.optionalFieldOf("geometry").forGetter(RegionBlend::geometry))
                .apply(i, RegionBlend::new));

        @Override
        public DensityFunction bind(RegionLayout layout, List<PlaceSlot> levelled) {
            for (String id : layout.regionIds()) {
                if (!regions.containsKey(id)) throw new IllegalArgumentException("region_blend has no entry for region " + id);
            }
            for (String id : regions.keySet()) {
                if (layout.region(id).isEmpty()) throw new IllegalArgumentException("region_blend has an entry for unknown region " + id);
            }
            return new RegionBlend(regions, width, Optional.of(layout.geometry()));
        }

        @Override
        public DensityFunction rewriteChildren(DfRewriteRule rule) {
            Map<String, DensityFunction> rewritten = new LinkedHashMap<>();
            boolean changed = false;
            for (Map.Entry<String, DensityFunction> e : regions.entrySet()) {
                DensityFunction child = rule.rewrite(e.getValue());
                changed |= child != e.getValue();
                rewritten.put(e.getKey(), child);
            }
            return changed ? new RegionBlend(rewritten, width, geometry) : this;
        }

        @Override
        public Interval range() {
            return Interval.encapsulating(regions.values().stream().map(DensityFunction::range).toList());
        }

        @Override
        public int domainAxes() {
            int axes = AXIS_X | AXIS_Z;
            for (DensityFunction child : regions.values()) axes |= child.domainAxes();
            return axes;
        }

        @Override
        public MapCodec<RegionBlend> codec() {
            return CODEC;
        }

        @Override
        public DensitySampler compileSampler(CompileContext context) {
            RegionGeometry g = bound(geometry);
            List<DensitySampler> children = new ArrayList<>();
            for (int i = 0; i < g.regionCount(); i++) children.add(regions.get(g.regionAt(i)).compileSampler(context));
            return new BlendSampler(children, (x, z, out) -> g.weights(x, z, width, out));
        }
    }

    /** {@code inside} on the map, fading over {@code width} blocks beyond its edge into {@code outside}. */
    record MapEdgeBlend(DensityFunction inside, DensityFunction outside, float width, Optional<RegionGeometry> geometry) implements LayoutFunction {
        static final MapCodec<MapEdgeBlend> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                        DensityFunction.CODEC.fieldOf("inside").forGetter(MapEdgeBlend::inside),
                        DensityFunction.CODEC.fieldOf("outside").forGetter(MapEdgeBlend::outside),
                        Codec.floatRange(1.0F, 4096.0F).fieldOf("width").forGetter(MapEdgeBlend::width),
                        GEOMETRY_CODEC.optionalFieldOf("geometry").forGetter(MapEdgeBlend::geometry))
                .apply(i, MapEdgeBlend::new));

        @Override
        public DensityFunction bind(RegionLayout layout, List<PlaceSlot> levelled) {
            return new MapEdgeBlend(inside, outside, width, Optional.of(layout.geometry()));
        }

        @Override
        public DensityFunction rewriteChildren(DfRewriteRule rule) {
            DensityFunction in = rule.rewrite(inside);
            DensityFunction out = rule.rewrite(outside);
            return in == inside && out == outside ? this : new MapEdgeBlend(in, out, width, geometry);
        }

        @Override
        public Interval range() {
            return Interval.encapsulating(inside.range(), outside.range());
        }

        @Override
        public int domainAxes() {
            return AXIS_X | AXIS_Z | inside.domainAxes() | outside.domainAxes();
        }

        @Override
        public MapCodec<MapEdgeBlend> codec() {
            return CODEC;
        }

        @Override
        public DensitySampler compileSampler(CompileContext context) {
            RegionGeometry g = bound(geometry);
            return new BlendSampler(List.of(inside.compileSampler(context), outside.compileSampler(context)), (x, z, out) -> {
                out[0] = (float) g.insideWeight(x, z, width);
                out[1] = 1.0F - out[0];
            });
        }
    }

    /** Distance from a landmark's or place's center, in units of its radius: 0 in the middle, 1 at its rim, more beyond. */
    record SlotDistance(String slot, Optional<Circle> circle) implements LayoutFunction {
        record Circle(double x, double z, int radius) {
            static final Codec<Circle> CODEC = RecordCodecBuilder.create(i -> i.group(
                            Codec.DOUBLE.fieldOf("x").forGetter(Circle::x),
                            Codec.DOUBLE.fieldOf("z").forGetter(Circle::z),
                            Codec.INT.fieldOf("radius").forGetter(Circle::radius))
                    .apply(i, Circle::new));
        }

        static final MapCodec<SlotDistance> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                        Codec.STRING.fieldOf("slot").forGetter(SlotDistance::slot),
                        Circle.CODEC.optionalFieldOf("circle").forGetter(SlotDistance::circle))
                .apply(i, SlotDistance::new));

        @Override
        public DensityFunction bind(RegionLayout layout, List<PlaceSlot> levelled) {
            Slot found = layout.slots().filter(s -> s.id().equals(slot)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("slot_distance names unknown slot " + slot));
            RegionLayout.Point c = layout.centerOf(found);
            return new SlotDistance(slot, Optional.of(new Circle(c.x(), c.z(), found.radius())));
        }

        @Override
        public DensityFunction rewriteChildren(DfRewriteRule rule) {
            return this;
        }

        @Override
        public Interval range() {
            return Interval.of(0.0F, Float.POSITIVE_INFINITY);
        }

        @Override
        public int domainAxes() {
            return AXIS_X | AXIS_Z;
        }

        @Override
        public MapCodec<SlotDistance> codec() {
            return CODEC;
        }

        @Override
        public DensitySampler compileSampler(CompileContext context) {
            Circle c = bound(circle);
            return (ColumnSampler) (x, z) -> (float) (Math.hypot(x - c.x(), z - c.z()) / c.radius());
        }
    }

    /** Blocks to the edge of the nearest of the named flows of a landmark, negative inside one, at most {@link #FAR}. */
    record SlotFlow(String slot, List<String> flows, Optional<SlotDistance.Circle> circle, List<LavaFlow> found) implements LayoutFunction {
        static final float FAR = 1000.0F;

        static final Codec<LavaFlow> FLOW_CODEC = RecordCodecBuilder.create(i -> i.group(
                        Codec.STRING.fieldOf("id").forGetter(LavaFlow::id),
                        Codec.STRING.fieldOf("block").forGetter(LavaFlow::block),
                        Codec.DOUBLE.fieldOf("angle").forGetter(LavaFlow::angle),
                        Codec.DOUBLE.fieldOf("from").forGetter(LavaFlow::from),
                        Codec.DOUBLE.fieldOf("to").forGetter(LavaFlow::to),
                        Codec.DOUBLE.fieldOf("width").forGetter(LavaFlow::width),
                        Codec.DOUBLE.fieldOf("bend").forGetter(LavaFlow::bend))
                .apply(i, LavaFlow::new));

        static final MapCodec<SlotFlow> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                        Codec.STRING.fieldOf("slot").forGetter(SlotFlow::slot),
                        Codec.STRING.listOf().fieldOf("flows").forGetter(SlotFlow::flows),
                        SlotDistance.Circle.CODEC.optionalFieldOf("circle").forGetter(SlotFlow::circle),
                        FLOW_CODEC.listOf().optionalFieldOf("found", List.of()).forGetter(SlotFlow::found))
                .apply(i, SlotFlow::new));

        @Override
        public DensityFunction bind(RegionLayout layout, List<PlaceSlot> levelled) {
            Landmark landmark = layout.landmarks().stream().filter(l -> l.id().equals(slot)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("slot_flow names unknown landmark " + slot));
            List<LavaFlow> bound = flows.stream().map(id -> landmark.flows().stream().filter(f -> f.id().equals(id)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("slot_flow names unknown flow " + id + " of " + slot))).toList();
            RegionLayout.Point c = layout.centerOf(landmark);
            return new SlotFlow(slot, flows, Optional.of(new SlotDistance.Circle(c.x(), c.z(), landmark.radius())), bound);
        }

        @Override
        public DensityFunction rewriteChildren(DfRewriteRule rule) {
            return this;
        }

        @Override
        public Interval range() {
            return Interval.of(-FAR, FAR);
        }

        @Override
        public int domainAxes() {
            return AXIS_X | AXIS_Z;
        }

        @Override
        public MapCodec<SlotFlow> codec() {
            return CODEC;
        }

        @Override
        public DensitySampler compileSampler(CompileContext context) {
            SlotDistance.Circle c = bound(circle);
            return (ColumnSampler) (x, z) -> {
                double dx = x - c.x();
                double dz = z - c.z();
                if (Math.hypot(dx, dz) > c.radius() * 1.5) return FAR;
                double least = FAR;
                for (LavaFlow flow : found) least = Math.min(least, flow.distance(dx, dz, c.radius()));
                return (float) least;
            };
        }
    }

    /**
     * Ridges and gullies running down from the middle of a slot, from 0 in a gully to 1 on a crest. About {@code count}
     * go around it; {@code stretch} is how often they wander or split on the way down.
     */
    record SlotRidges(String slot, int count, float stretch, int salt, Optional<SlotDistance.Circle> circle) implements LayoutFunction {
        static final MapCodec<SlotRidges> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                        Codec.STRING.fieldOf("slot").forGetter(SlotRidges::slot),
                        Codec.intRange(2, 512).fieldOf("count").forGetter(SlotRidges::count),
                        Codec.floatRange(0.0F, 64.0F).fieldOf("stretch").forGetter(SlotRidges::stretch),
                        Codec.INT.fieldOf("salt").forGetter(SlotRidges::salt),
                        SlotDistance.Circle.CODEC.optionalFieldOf("circle").forGetter(SlotRidges::circle))
                .apply(i, SlotRidges::new));

        @Override
        public DensityFunction bind(RegionLayout layout, List<PlaceSlot> levelled) {
            return new SlotRidges(slot, count, stretch, salt, ((SlotDistance) new SlotDistance(slot, Optional.empty()).bind(layout, levelled)).circle());
        }

        @Override
        public DensityFunction rewriteChildren(DfRewriteRule rule) {
            return this;
        }

        @Override
        public Interval range() {
            return Interval.of(0.0F, 1.0F);
        }

        @Override
        public int domainAxes() {
            return AXIS_X | AXIS_Z;
        }

        @Override
        public MapCodec<SlotRidges> codec() {
            return CODEC;
        }

        @Override
        public DensitySampler compileSampler(CompileContext context) {
            SlotDistance.Circle c = bound(circle);
            return (ColumnSampler) (x, z) -> {
                double around = RegionLayout.angleOf(x - c.x(), z - c.z()) / 360.0 * count;
                double down = Math.hypot(x - c.x(), z - c.z()) / c.radius() * stretch;
                int a = (int) Math.floor(around);
                int d = (int) Math.floor(down);
                double u = smooth(around - a);
                double v = smooth(down - d);
                double near = corner(a, d) * (1.0 - u) + corner(a + 1, d) * u;
                double far = corner(a, d + 1) * (1.0 - u) + corner(a + 1, d + 1) * u;
                return (float) (1.0 - Math.abs(near * (1.0 - v) + far * v));
            };
        }

        private static double smooth(double t) {
            return t * t * (3.0 - 2.0 * t);
        }

        /** Alternating signs around the slot make one crest between every two corners; their sizes vary. */
        private double corner(int around, int down) {
            int a = Math.floorMod(around, count);
            long h = (a * 73428767L ^ down * 912931L ^ salt * 19349663L) * 0x9E3779B97F4A7C15L;
            double size = 0.35 + 0.65 * ((h >>> 40) & 0xFFFF) / 65535.0;
            return a % 2 == 0 ? size : -size;
        }
    }

    /** Distance in blocks to the nearest border line of one kind ({@code center}, {@code ring} or {@code edge}). */
    record BorderDistance(Border border, Optional<RegionGeometry> geometry) implements LayoutFunction {
        static final MapCodec<BorderDistance> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                        BORDER_CODEC.fieldOf("border").forGetter(BorderDistance::border),
                        GEOMETRY_CODEC.optionalFieldOf("geometry").forGetter(BorderDistance::geometry))
                .apply(i, BorderDistance::new));

        @Override
        public DensityFunction bind(RegionLayout layout, List<PlaceSlot> levelled) {
            return new BorderDistance(border, Optional.of(layout.geometry()));
        }

        @Override
        public DensityFunction rewriteChildren(DfRewriteRule rule) {
            return this;
        }

        @Override
        public Interval range() {
            return Interval.of(0.0F, Float.POSITIVE_INFINITY);
        }

        @Override
        public int domainAxes() {
            return AXIS_X | AXIS_Z;
        }

        @Override
        public MapCodec<BorderDistance> codec() {
            return CODEC;
        }

        @Override
        public DensitySampler compileSampler(CompileContext context) {
            RegionGeometry g = bound(geometry);
            return (ColumnSampler) (x, z) -> (float) g.borderDistance(border, x, z);
        }
    }

    /**
     * {@code input}, but level on each place whose ground is levelled, fading back to the input between the slot's rim and
     * the end of its range (decisions 0015, 0016). A place takes its own value from {@code places}, or else {@code value}.
     * With neither it takes the median of the input inside its circle, which depends only on the layout and the seed.
     */
    record AtPlaces(DensityFunction input, Optional<Float> value, Map<String, Level> places, Optional<List<Spot>> spots) implements LayoutFunction {
        record Level(float value) {
            static final Codec<Level> CODEC = RecordCodecBuilder.create(i -> i.group(
                            Codec.FLOAT.fieldOf("value").forGetter(Level::value))
                    .apply(i, Level::new));
        }

        record Spot(double x, double z, double inner, double outer, Optional<Float> value) {
            static final Codec<Spot> CODEC = RecordCodecBuilder.create(i -> i.group(
                            Codec.DOUBLE.fieldOf("x").forGetter(Spot::x),
                            Codec.DOUBLE.fieldOf("z").forGetter(Spot::z),
                            Codec.DOUBLE.fieldOf("inner").forGetter(Spot::inner),
                            Codec.DOUBLE.fieldOf("outer").forGetter(Spot::outer),
                            Codec.FLOAT.optionalFieldOf("value").forGetter(Spot::value))
                    .apply(i, Spot::new));

            float weight(int blockX, int blockZ) {
                double t = (outer - Math.hypot(blockX - x, blockZ - z)) / (outer - inner);
                if (t <= 0.0) return 0.0F;
                if (t >= 1.0) return 1.0F;
                return (float) (t * t * (3.0 - 2.0 * t));
            }
        }

        // Worlds saved before decision 0016 also carry the reach of each place here; their spots already have it in them.
        static final MapCodec<AtPlaces> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                        DensityFunction.CODEC.fieldOf("input").forGetter(AtPlaces::input),
                        Codec.FLOAT.optionalFieldOf("value").forGetter(AtPlaces::value),
                        Codec.unboundedMap(Codec.STRING, Level.CODEC).optionalFieldOf("places", Map.of()).forGetter(AtPlaces::places),
                        Spot.CODEC.listOf().optionalFieldOf("spots").forGetter(AtPlaces::spots))
                .apply(i, AtPlaces::new));

        @Override
        public DensityFunction bind(RegionLayout layout, List<PlaceSlot> levelled) {
            for (String id : places.keySet()) {
                if (layout.places().stream().noneMatch(s -> s.id().equals(id))) {
                    throw new IllegalArgumentException("at_places names unknown place " + id);
                }
            }
            List<Spot> bound = new ArrayList<>();
            for (PlaceSlot slot : levelled) {
                if (slot.range() <= slot.radius()) throw new IllegalArgumentException("place " + slot.id() + " is levelled but has no reach");
                RegionLayout.Point c = layout.centerOf(slot);
                Optional<Float> own = Optional.ofNullable(places.get(slot.id())).map(Level::value).or(() -> value);
                bound.add(new Spot(c.x(), c.z(), slot.radius(), slot.range(), own));
            }
            return new AtPlaces(input, Optional.empty(), Map.of(), Optional.of(List.copyOf(bound)));
        }

        @Override
        public DensityFunction rewriteChildren(DfRewriteRule rule) {
            DensityFunction rewritten = rule.rewrite(input);
            return rewritten == input ? this : new AtPlaces(rewritten, value, places, spots);
        }

        @Override
        public Interval range() {
            List<Interval> ranges = new ArrayList<>(List.of(input.range()));
            value.ifPresent(v -> ranges.add(Interval.of(v, v)));
            places.values().forEach(l -> ranges.add(Interval.of(l.value(), l.value())));
            spots.orElse(List.of()).forEach(s -> s.value().ifPresent(v -> ranges.add(Interval.of(v, v))));
            return Interval.encapsulating(ranges);
        }

        @Override
        public int domainAxes() {
            return AXIS_X | AXIS_Z | input.domainAxes();
        }

        @Override
        public MapCodec<AtPlaces> codec() {
            return CODEC;
        }

        @Override
        public DensitySampler compileSampler(CompileContext context) {
            return new PlaceSampler(input.compileSampler(context), bound(spots));
        }
    }

    final class PlaceSampler implements DensitySampler {
        private final DensitySampler input;
        private final List<AtPlaces.Spot> spots;
        /** The value on each spot. Those found from the ground are empty until a column near them is asked for. */
        private final AtomicReferenceArray<Float> values;

        PlaceSampler(DensitySampler input, List<AtPlaces.Spot> spots) {
            this.input = input;
            this.spots = spots;
            this.values = new AtomicReferenceArray<>(spots.stream().map(s -> s.value().orElse(null)).toArray(Float[]::new));
        }

        private float value(int index) {
            Float known = values.get(index);
            if (known != null) return known;
            AtPlaces.Spot spot = spots.get(index);
            // Two threads may both work this out; they get the same answer.
            float found = SlotGround.median((x, z) -> input.sampleValue(SamplerContext.EMPTY_UNCACHED, x, 0, z), spot.x(), spot.z(), spot.inner());
            values.set(index, found);
            return found;
        }

        @Override
        public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
            float value = input.sampleValue(context, blockX, blockY, blockZ);
            for (int i = 0; i < spots.size(); i++) {
                float w = spots.get(i).weight(blockX, blockZ);
                if (w > 0.0F) value += (value(i) - value) * w;
            }
            return value;
        }

        @Override
        public void sampleVolume(SamplerContext context, DensityBuffer output, DensityVolume volume) {
            input.sampleVolume(context, output, volume);
            for (int i = 0; i < spots.size(); i++) {
                AtPlaces.Spot spot = spots.get(i);
                int index = 0;
                for (int z = 0; z < volume.sizeZ(); z++) {
                    for (int x = 0; x < volume.sizeX(); x++, index += volume.sizeY()) {
                        float w = spot.weight(volume.blockX(x), volume.blockZ(z));
                        if (w <= 0.0F) continue;
                        for (int y = 0; y < volume.sizeY(); y++) {
                            float value = output.get(index + y);
                            output.addTo(index + y, (value(i) - value) * w);
                        }
                    }
                }
            }
        }
    }

    interface Weights {
        void at(int blockX, int blockZ, float[] out);
    }

    /** Weighted sum of several samplers. A sampler with no weight in the sampled volume is not run at all. */
    record BlendSampler(List<DensitySampler> children, Weights weights) implements DensitySampler {
        @Override
        public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
            float[] w = new float[children.size()];
            weights.at(blockX, blockZ, w);
            float sum = 0.0F;
            for (int i = 0; i < w.length; i++) {
                if (w[i] > 0.0F) sum += w[i] * children.get(i).sampleValue(context, blockX, blockY, blockZ);
            }
            return sum;
        }

        @Override
        public void sampleVolume(SamplerContext context, DensityBuffer output, DensityVolume volume) {
            int columns = volume.sizeX() * volume.sizeZ();
            int n = children.size();
            float[][] w = new float[columns][n];
            boolean[] used = new boolean[n];
            int column = 0;
            for (int z = 0; z < volume.sizeZ(); z++) {
                for (int x = 0; x < volume.sizeX(); x++) {
                    float[] at = w[column++];
                    weights.at(volume.blockX(x), volume.blockZ(z), at);
                    for (int i = 0; i < n; i++) used[i] |= at[i] > 0.0F;
                }
            }
            output.fill(0.0F);
            for (int i = 0; i < n; i++) {
                if (!used[i]) continue;
                try (ScopedDensityBuffer buffer = context.acquireBuffer(volume)) {
                    children.get(i).sampleVolume(context, buffer, volume);
                    int index = 0;
                    for (column = 0; column < columns; column++) {
                        float at = w[column][i];
                        for (int y = 0; y < volume.sizeY(); y++, index++) {
                            if (at > 0.0F) output.addTo(index, at * buffer.get(index));
                        }
                    }
                }
            }
        }
    }
}
