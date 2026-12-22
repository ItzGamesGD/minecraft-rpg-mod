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
import java.util.List;
import java.util.Map;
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
 * region; outside the map it hands over to {@code outside} (vanilla overworld biomes). The layout is stored inside
 * the world's own settings, so editing the preset file later never moves the regions of a world that already exists.
 */
public final class RegionBiomeSource extends BiomeSource {
    /** Ocean where vanilla's continentalness is below this, as vanilla does for its shores (gray box). */
    private static final float OCEAN_BELOW = -0.19F;

    static final Codec<RegionLayout> LAYOUT_CODEC = Codec.PASSTHROUGH.comapFlatMap(RegionBiomeSource::readLayout,
            layout -> new Dynamic<>(JsonOps.INSTANCE, layout.toJson()));

    public static final MapCodec<RegionBiomeSource> CODEC = RecordCodecBuilder.<RegionBiomeSource>mapCodec(i -> i.group(
                    LAYOUT_CODEC.fieldOf("layout").forGetter(RegionBiomeSource::layout),
                    Codec.unboundedMap(Codec.STRING, RegionPalette.CODEC).fieldOf("biomes").forGetter(RegionBiomeSource::palettes),
                    BiomeSource.CODEC.fieldOf("outside").forGetter(RegionBiomeSource::outside))
            .apply(i, RegionBiomeSource::new))
            .validate(RegionBiomeSource::check);

    private final RegionLayout layout;
    private final Map<String, RegionPalette> palettes;
    private final BiomeSource outside;

    public RegionBiomeSource(RegionLayout layout, Map<String, RegionPalette> palettes, BiomeSource outside) {
        this.layout = layout;
        this.palettes = Map.copyOf(palettes);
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
        return DataResult.success(source);
    }

    public RegionLayout layout() {
        return layout;
    }

    public Map<String, RegionPalette> palettes() {
        return palettes;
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
        return Stream.concat(palettes.values().stream().flatMap(RegionPalette::all), outside.possibleBiomes().stream());
    }

    @Override
    public BiomeResolver createResolver(Climate.Sampler sampler) {
        BiomeResolver outsideResolver = outside.createResolver(sampler);
        return (quartX, quartY, quartZ) -> pick(sampler, outsideResolver, quartX, quartY, quartZ);
    }

    private Holder<Biome> pick(Climate.Sampler sampler, BiomeResolver outsideResolver, int quartX, int quartY, int quartZ) {
        RegionHit hit = layout.at(QuartPos.toBlock(quartX) + 2.0, QuartPos.toBlock(quartZ) + 2.0);
        if (!hit.inside()) return outsideResolver.getNoiseBiome(quartX, quartY, quartZ);
        RegionPalette palette = palettes.get(hit.region());
        if (hit.onBorder()) {
            return hit.style().kind() == BorderStyle.Kind.RIVER ? palette.river() : palette.peaks();
        }
        Climate.TargetPoint climate = sampler.sample(quartX, quartY, quartZ);
        if (Climate.unquantizeCoord(climate.continentalness()) < OCEAN_BELOW) return palette.ocean();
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
