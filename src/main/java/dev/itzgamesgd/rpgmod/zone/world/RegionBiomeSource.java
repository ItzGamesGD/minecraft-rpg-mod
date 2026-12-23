package dev.itzgamesgd.rpgmod.zone.world;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.zone.layout.BorderStyle;
import dev.itzgamesgd.rpgmod.zone.layout.RegionHit;
import dev.itzgamesgd.rpgmod.zone.layout.RegionLayout;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/**
 * Biome source of the 'RPG' world type (decisions 0012, 0013). Inside the map it gives each column a biome of its
 * region, or of the landmark or place standing there (decisions 0014, 0015); outside the map it hands over to {@code outside} (vanilla overworld biomes). The layout is stored inside
 * the world's own settings, so editing the preset file later never moves the regions of a world that already exists.
 */
public final class RegionBiomeSource extends BiomeSource {
    static final Codec<RegionLayout> LAYOUT_CODEC = Codec.PASSTHROUGH.comapFlatMap(RegionBiomeSource::readLayout,
            layout -> new Dynamic<>(JsonOps.INSTANCE, layout.toJson()));

    public static final MapCodec<RegionBiomeSource> CODEC = RecordCodecBuilder.<RegionBiomeSource>mapCodec(i -> i.group(
                    LAYOUT_CODEC.fieldOf("layout").forGetter(RegionBiomeSource::layout),
                    Codec.unboundedMap(Codec.STRING, RegionPalette.CODEC).fieldOf("biomes").forGetter(RegionBiomeSource::palettes),
                    Codec.unboundedMap(Codec.STRING, Biome.CODEC).optionalFieldOf("landmark_biomes", Map.of()).forGetter(RegionBiomeSource::landmarkBiomes),
                    Codec.unboundedMap(Codec.STRING, PlaceBiome.CODEC).optionalFieldOf("place_biomes", Map.of()).forGetter(RegionBiomeSource::placeBiomes),
                    BiomeSource.CODEC.fieldOf("outside").forGetter(RegionBiomeSource::outside))
            .apply(i, RegionBiomeSource::new))
            .validate(RegionBiomeSource::check);

    /**
     * The biome on and around a place slot, out to {@code reach} times its radius (decision 0015). A biome without trees
     * keeps the forest out of the elves' town, and vanilla villages do not start in the mod's own biomes.
     */
    public record PlaceBiome(Holder<Biome> biome, double reach) {
        static final Codec<PlaceBiome> CODEC = RecordCodecBuilder.create(i -> i.group(
                        Biome.CODEC.fieldOf("biome").forGetter(PlaceBiome::biome),
                        Codec.doubleRange(1.0, 16.0).fieldOf("reach").forGetter(PlaceBiome::reach))
                .apply(i, PlaceBiome::new));
    }

    private record PlaceCircle(double x, double z, double radius, Holder<Biome> biome) {
    }

    private final RegionLayout layout;
    private final Map<String, RegionPalette> palettes;
    private final Map<String, Holder<Biome>> landmarkBiomes;
    private final Map<String, PlaceBiome> placeBiomes;
    private final List<PlaceCircle> placeCircles;
    private final BiomeSource outside;

    public RegionBiomeSource(RegionLayout layout, Map<String, RegionPalette> palettes, Map<String, Holder<Biome>> landmarkBiomes,
                             Map<String, PlaceBiome> placeBiomes, BiomeSource outside) {
        this.layout = layout;
        // Sorted, because the order of the biomes decides where grass and ores are put, and Map.copyOf shuffles on every launch.
        this.palettes = Collections.unmodifiableMap(new TreeMap<>(palettes));
        this.landmarkBiomes = Collections.unmodifiableMap(new TreeMap<>(landmarkBiomes));
        this.placeBiomes = Collections.unmodifiableMap(new TreeMap<>(placeBiomes));
        this.placeCircles = layout.places().stream().filter(p -> placeBiomes.containsKey(p.id())).map(p -> {
            RegionLayout.Point c = layout.centerOf(p);
            PlaceBiome own = placeBiomes.get(p.id());
            return new PlaceCircle(c.x(), c.z(), p.radius() * own.reach(), own.biome());
        }).toList();
        this.outside = outside;
    }

    private static DataResult<RegionLayout> readLayout(Dynamic<?> dynamic) {
        JsonElement json = dynamic.convert(JsonOps.INSTANCE).getValue();
        if (!json.isJsonObject()) return DataResult.error(() -> "region layout must be an object");
        try {
            return DataResult.success(RegionLayout.parse(json.getAsJsonObject()));
        } catch (RuntimeException e) {
            return DataResult.error(() -> "bad region layout: " + e.getMessage());
        }
    }

    private static DataResult<RegionBiomeSource> check(RegionBiomeSource source) {
        for (String id : source.layout.regionIds()) {
            if (!source.palettes.containsKey(id)) return DataResult.error(() -> "region " + id + " has no biomes");
        }
        for (String id : source.palettes.keySet()) {
            if (source.layout.region(id).isEmpty()) return DataResult.error(() -> "biomes given for unknown region " + id);
        }
        for (String id : source.landmarkBiomes.keySet()) {
            if (source.layout.landmarks().stream().noneMatch(l -> l.id().equals(id))) {
                return DataResult.error(() -> "biome given for unknown landmark " + id);
            }
        }
        for (String id : source.placeBiomes.keySet()) {
            if (source.layout.places().stream().noneMatch(p -> p.id().equals(id))) {
                return DataResult.error(() -> "biome given for unknown place " + id);
            }
        }
        return DataResult.success(source);
    }

    public RegionLayout layout() {
        return layout;
    }

    public Map<String, RegionPalette> palettes() {
        return palettes;
    }

    /** The biome of each landmark that has its own; the others keep their region's biomes. */
    public Map<String, Holder<Biome>> landmarkBiomes() {
        return landmarkBiomes;
    }

    /** The biome of each place that has its own. */
    public Map<String, PlaceBiome> placeBiomes() {
        return placeBiomes;
    }

    public BiomeSource outside() {
        return outside;
    }

    @Override
    protected MapCodec<? extends BiomeSource> codec() {
        return CODEC;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return Stream.of(palettes.values().stream().flatMap(RegionPalette::all), landmarkBiomes.values().stream(),
                placeCircles.stream().map(PlaceCircle::biome), outside.possibleBiomes().stream()).flatMap(s -> s);
    }

    @Override
    public BiomeResolver createResolver(Climate.Sampler sampler) {
        BiomeResolver outsideResolver = outside.createResolver(sampler);
        return (quartX, quartY, quartZ) -> pick(sampler, outsideResolver, quartX, quartY, quartZ);
    }

    private Holder<Biome> pick(Climate.Sampler sampler, BiomeResolver outsideResolver, int quartX, int quartY, int quartZ) {
        double x = QuartPos.toBlock(quartX) + 2.0;
        double z = QuartPos.toBlock(quartZ) + 2.0;
        RegionHit hit = layout.at(x, z);
        if (!hit.inside()) return outsideResolver.getNoiseBiome(quartX, quartY, quartZ);
        RegionPalette palette = palettes.get(hit.region());
        if (hit.onBorder()) {
            return hit.style().kind() == BorderStyle.Kind.RIVER ? palette.river() : palette.peaks();
        }
        for (PlaceCircle place : placeCircles) {
            if (Math.hypot(x - place.x(), z - place.z()) <= place.radius()) return place.biome();
        }
        Holder<Biome> own = layout.landmarkAt(x, z).map(l -> landmarkBiomes.get(l.id())).orElse(null);
        if (own != null) return own;
        Climate.TargetPoint climate = sampler.sample(quartX, quartY, quartZ);
        float humidity = Climate.unquantizeCoord(climate.humidity());
        int size = palette.land().size();
        int index = Math.max(0, Math.min(size - 1, (int) ((humidity + 1.0F) * 0.5F * size)));
        return palette.land().get(index);
    }

    @Override
    public void addDebugInfo(List<String> result, BlockPos feetPos, Climate.Sampler sampler) {
        RegionHit hit = layout.at(feetPos.getX() + 0.5, feetPos.getZ() + 0.5);
        result.add("RPG region: " + (hit.inside() ? hit.region() : "outside the map") + ", "
                + hit.border().name().toLowerCase() + " border " + Math.round(hit.borderDistance()) + " blocks");
        outside.addDebugInfo(result, feetPos, sampler);
    }
}
