package dev.itzgamesgd.rpgmod.zone.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.zone.layout.Border;
import dev.itzgamesgd.rpgmod.zone.layout.RegionGeometry;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.layout.Slot;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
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
    /** This function with the layout's coordinates written in. Children are left alone. */
    DensityFunction bind(RegionLayout layout);

    static void register() {
        register("region_blend", RegionBlend.CODEC);
        register("map_edge_blend", MapEdgeBlend.CODEC);
        register("slot_distance", SlotDistance.CODEC);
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
        public DensityFunction bind(RegionLayout layout) {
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
        public DensityFunction bind(RegionLayout layout) {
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
        public DensityFunction bind(RegionLayout layout) {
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

    /** Distance in blocks to the nearest border line of one kind ({@code center}, {@code ring} or {@code edge}). */
    record BorderDistance(Border border, Optional<RegionGeometry> geometry) implements LayoutFunction {
        static final MapCodec<BorderDistance> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                        BORDER_CODEC.fieldOf("border").forGetter(BorderDistance::border),
                        GEOMETRY_CODEC.optionalFieldOf("geometry").forGetter(BorderDistance::geometry))
                .apply(i, BorderDistance::new));

        @Override
        public DensityFunction bind(RegionLayout layout) {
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
     * {@code input}, but a fixed value on each named place slot, fading back to the input between the slot's rim and
     * {@code reach} times its radius (decision 0015). It levels the ground that towns, towers and boss grounds stand on.
     */
    record AtPlaces(DensityFunction input, Map<String, Level> places, List<Spot> spots) implements LayoutFunction {
        record Level(float value, float reach) {
            static final Codec<Level> CODEC = RecordCodecBuilder.create(i -> i.group(
                            Codec.FLOAT.fieldOf("value").forGetter(Level::value),
                            Codec.floatRange(1.01F, 16.0F).fieldOf("reach").forGetter(Level::reach))
                    .apply(i, Level::new));
        }

        record Spot(double x, double z, double inner, double outer, float value) {
            static final Codec<Spot> CODEC = RecordCodecBuilder.create(i -> i.group(
                            Codec.DOUBLE.fieldOf("x").forGetter(Spot::x),
                            Codec.DOUBLE.fieldOf("z").forGetter(Spot::z),
                            Codec.DOUBLE.fieldOf("inner").forGetter(Spot::inner),
                            Codec.DOUBLE.fieldOf("outer").forGetter(Spot::outer),
                            Codec.FLOAT.fieldOf("value").forGetter(Spot::value))
                    .apply(i, Spot::new));

            float weight(int blockX, int blockZ) {
                double t = (outer - Math.hypot(blockX - x, blockZ - z)) / (outer - inner);
                if (t <= 0.0) return 0.0F;
                if (t >= 1.0) return 1.0F;
                return (float) (t * t * (3.0 - 2.0 * t));
            }
        }

        static final MapCodec<AtPlaces> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                        DensityFunction.CODEC.fieldOf("input").forGetter(AtPlaces::input),
                        Codec.unboundedMap(Codec.STRING, Level.CODEC).fieldOf("places").forGetter(AtPlaces::places),
                        Spot.CODEC.listOf().optionalFieldOf("spots", List.of()).forGetter(AtPlaces::spots))
                .apply(i, AtPlaces::new));

        @Override
        public DensityFunction bind(RegionLayout layout) {
            List<Spot> bound = new ArrayList<>();
            new TreeMap<>(places).forEach((id, level) -> {
                Slot slot = layout.places().stream().filter(s -> s.id().equals(id)).findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("at_places names unknown place " + id));
                RegionLayout.Point c = layout.centerOf(slot);
                bound.add(new Spot(c.x(), c.z(), slot.radius(), slot.radius() * (double) level.reach(), level.value()));
            });
            return new AtPlaces(input, places, List.copyOf(bound));
        }

        @Override
        public DensityFunction rewriteChildren(DfRewriteRule rule) {
            DensityFunction rewritten = rule.rewrite(input);
            return rewritten == input ? this : new AtPlaces(rewritten, places, spots);
        }

        @Override
        public Interval range() {
            List<Interval> ranges = new ArrayList<>(List.of(input.range()));
            places.values().forEach(l -> ranges.add(Interval.of(l.value(), l.value())));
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
            if (spots.size() != places.size()) bound(Optional.empty());
            return new PlaceSampler(input.compileSampler(context), spots);
        }
    }

    record PlaceSampler(DensitySampler input, List<AtPlaces.Spot> spots) implements DensitySampler {
        @Override
        public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
            float value = input.sampleValue(context, blockX, blockY, blockZ);
            for (AtPlaces.Spot spot : spots) {
                float w = spot.weight(blockX, blockZ);
                if (w > 0.0F) value += (spot.value() - value) * w;
            }
            return value;
        }

        @Override
        public void sampleVolume(SamplerContext context, DensityBuffer output, DensityVolume volume) {
            input.sampleVolume(context, output, volume);
            for (AtPlaces.Spot spot : spots) {
                int index = 0;
                for (int z = 0; z < volume.sizeZ(); z++) {
                    for (int x = 0; x < volume.sizeX(); x++, index += volume.sizeY()) {
                        float w = spot.weight(volume.blockX(x), volume.blockZ(z));
                        if (w <= 0.0F) continue;
                        for (int y = 0; y < volume.sizeY(); y++) {
                            float value = output.get(index + y);
                            output.addTo(index + y, (spot.value() - value) * w);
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
