package dev.itzgamesgd.rpgmod.zone.world;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.RpgIds;
import dev.itzgamesgd.rpgmod.zone.layout.PlaceSlot;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import dev.itzgamesgd.rpgmod.zone.structure.SiteStructure;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/**
 * The generator type {@code rpgmod:regions} (decision 0014): the noise settings named by {@code settings} (vanilla's),
 * with some of the density functions inside them swapped for the mod's own ({@code density_functions}) and with the
 * mod's own surface rule. {@code place_structures} are the structure sets that build on the layout's places, so that the
 * ground is levelled where something will stand (decision 0016). Naming what to swap keeps vanilla's caves, ores and
 * water without copying any of its JSON.
 *
 * <p>This type exists only in data files. Reading it gives an ordinary {@link NoiseBasedChunkGenerator} whose settings
 * are written out in full with the layout's coordinates in them, and that is what a world saves. So changing the
 * terrain files later never makes a world that already exists break at its next unexplored chunk.
 */
public record RegionTerrain(BiomeSource biomeSource, Holder<NoiseGeneratorSettings> settings,
                            Map<ResourceKey<DensityFunction>, DensityFunction> densityFunctions, Holder<MaterialRule> materialRule,
                            HolderSet<StructureSet> placeStructures) {
    private static final MapCodec<RegionTerrain> SPEC_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                    BiomeSource.CODEC.fieldOf("biome_source").forGetter(RegionTerrain::biomeSource),
                    NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(RegionTerrain::settings),
                    Codec.unboundedMap(ResourceKey.codec(Registries.DENSITY_FUNCTION), DensityFunction.CODEC)
                            .fieldOf("density_functions").forGetter(RegionTerrain::densityFunctions),
                    MaterialRule.HOLDER_CODEC.fieldOf("material_rule").forGetter(RegionTerrain::materialRule),
                    RegistryCodecs.holderSet(Registries.STRUCTURE_SET).optionalFieldOf("place_structures", HolderSet.empty())
                            .forGetter(RegionTerrain::placeStructures))
            .apply(i, RegionTerrain::new));

    public static final MapCodec<NoiseBasedChunkGenerator> CODEC = SPEC_CODEC.flatXmap(RegionTerrain::toGenerator,
            generator -> DataResult.error(() -> "rpgmod:regions is only read from data files; worlds save minecraft:noise"));

    private DataResult<NoiseBasedChunkGenerator> toGenerator() {
        if (!(biomeSource instanceof RegionBiomeSource regions)) {
            return DataResult.error(() -> "rpgmod:regions needs an rpgmod:region_layout biome source");
        }
        return DataResult.success(new NoiseBasedChunkGenerator(biomeSource, new WrittenOut(this, regions.layout())));
    }

    private NoiseGeneratorSettings writeOut(RegionLayout layout) {
        NoiseGeneratorSettings base = settings.value();
        Set<String> built = SiteStructure.placesBuiltBy(placeStructures.stream());
        DfRewriteRule swap = swap(layout, layout.places().stream().filter(p -> p.isLevelled(built.contains(p.id()))).toList());
        NoiseRouter r = base.noiseRouter();
        NoiseRouter router = new NoiseRouter(swap.rewrite(r.temperature()), swap.rewrite(r.vegetation()), swap.rewrite(r.continents()),
                swap.rewrite(r.erosion()), swap.rewrite(r.depth()), swap.rewrite(r.ridges()), swap.rewrite(r.chunkSurfaceLevel()),
                swap.rewrite(r.finalDensity()));
        Optional<Aquifer.Config> aquifers = base.aquifers().map(a -> new Aquifer.Config(swap.rewrite(a.barrierNoise()),
                swap.rewrite(a.fluidLevelFloodednessNoise()), swap.rewrite(a.fluidLevelSpreadNoise()), swap.rewrite(a.lavaNoise()),
                swap.rewrite(a.exclusion()), swap.rewrite(a.surfaceLevel())));
        List<NoiseGeneratorSettings.DebugFunctionEntry> debug = base.debugFunctions().functions().stream()
                .map(e -> new NoiseGeneratorSettings.DebugFunctionEntry(e.label(), swap.rewrite(e.function()))).toList();
        // No spawn target: the game starts a world at 0, 0, and ZoneModule then moves the start to the layout's own spot.
        return new NoiseGeneratorSettings(base.noiseSettings(), base.defaultBlock(), base.defaultFluid(), router, materialRule,
                List.of(), base.seaLevel(), base.disableMobGeneration(), aquifers, base.useLegacyRandomSource(),
                new NoiseGeneratorSettings.DebugFunctions(debug));
    }

    /** Swaps the named functions wherever the vanilla settings use them. A name that leads to no swap stays a name. */
    private DfRewriteRule swap(RegionLayout layout, List<PlaceSlot> levelled) {
        DfRewriteRule bind = new ByName() {
            @Override
            boolean keepsName(ResourceKey<DensityFunction> key) {
                return !key.identifier().getNamespace().equals(RpgIds.MOD_ID);
            }

            @Override
            DensityFunction rewriteOther(DensityFunction function) {
                DensityFunction bound = function instanceof LayoutFunction own ? own.bind(layout, levelled) : function;
                return bound.rewriteChildren(this);
            }
        };
        return new ByName() {
            @Override
            DensityFunction rewriteNamed(ResourceKey<DensityFunction> key, DensityFunction value) {
                DensityFunction replacement = densityFunctions.get(key);
                // Inside a replacement the vanilla names mean vanilla's own functions again.
                return replacement != null ? bind.rewrite(replacement) : rewrite(value);
            }

            @Override
            DensityFunction rewriteOther(DensityFunction function) {
                return function.rewriteChildren(this);
            }
        };
    }

    /** Rewrites each named function once and keeps the name when nothing inside it changed. */
    private abstract static class ByName implements DfRewriteRule {
        private final Map<ResourceKey<DensityFunction>, DensityFunction> done = new HashMap<>();

        abstract DensityFunction rewriteOther(DensityFunction function);

        /** Whether a function in which nothing changed may stay a name, instead of being written out. */
        boolean keepsName(ResourceKey<DensityFunction> key) {
            return true;
        }

        DensityFunction rewriteNamed(ResourceKey<DensityFunction> key, DensityFunction value) {
            return rewrite(value);
        }

        @Override
        public DensityFunction rewrite(DensityFunction function) {
            if (!(function instanceof DensityFunctions.HolderHolder named)) {
                DensityFunction rewritten = rewriteOther(function);
                // Some vanilla functions (the noise shifts) hand back an equal copy of themselves when nothing changed.
                return rewritten.equals(function) ? function : rewritten;
            }
            Optional<ResourceKey<DensityFunction>> key = named.function().unwrapKey();
            if (key.isEmpty()) return rewrite(named.function().value());
            DensityFunction value = named.function().value();
            DensityFunction rewritten = done.get(key.get());
            if (rewritten == null) {
                rewritten = rewriteNamed(key.get(), value);
                done.put(key.get(), rewritten);
            }
            // The very same object, or everything that uses the name would count as changed and be written out too.
            return rewritten == value && keepsName(key.get()) ? function : rewritten;
        }
    }

    /**
     * The written-out settings, made on first use because the registries they come from are still filling up while a
     * world preset is being read. It has no name, so it is saved inline.
     */
    private static final class WrittenOut extends Holder.Reference<NoiseGeneratorSettings> {
        private final RegionTerrain terrain;
        private final RegionLayout layout;
        private volatile NoiseGeneratorSettings value;

        WrittenOut(RegionTerrain terrain, RegionLayout layout) {
            super(Type.STAND_ALONE, new HolderOwner<>() {
            }, null, null);
            this.terrain = terrain;
            this.layout = layout;
        }

        @Override
        public NoiseGeneratorSettings value() {
            if (value == null) {
                synchronized (this) {
                    if (value == null) value = terrain.writeOut(layout);
                }
            }
            return value;
        }

        @Override
        public Either<ResourceKey<NoiseGeneratorSettings>, NoiseGeneratorSettings> unwrap() {
            return Either.right(value());
        }

        @Override
        public Optional<ResourceKey<NoiseGeneratorSettings>> unwrapKey() {
            return Optional.empty();
        }

        @Override
        public Holder.Kind kind() {
            return Holder.Kind.DIRECT;
        }

        @Override
        public boolean is(Identifier key) {
            return false;
        }

        @Override
        public boolean is(ResourceKey<NoiseGeneratorSettings> key) {
            return false;
        }

        @Override
        public boolean is(TagKey<NoiseGeneratorSettings> tag) {
            return false;
        }

        @Override
        public boolean is(Holder<NoiseGeneratorSettings> holder) {
            return this == holder;
        }

        @Override
        public boolean is(Predicate<ResourceKey<NoiseGeneratorSettings>> predicate) {
            return false;
        }

        @Override
        public Stream<TagKey<NoiseGeneratorSettings>> tags() {
            return Stream.empty();
        }

        @Override
        public boolean isBound() {
            return true;
        }

        @Override
        public boolean canSerializeIn(HolderOwner<NoiseGeneratorSettings> owner) {
            return true;
        }

        @Override
        public String toString() {
            return "RegionTerrain{" + layout.radius() + "}";
        }
    }
}
