package dev.itzgamesgd.rpgmod.zone.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.biome.Biome;

/**
 * The biomes one region uses (decision 0013). {@code land} is picked by the vanilla humidity noise, {@code ocean}
 * where the vanilla continentalness noise makes sea, {@code peaks} on a ridge border and {@code river} on a river
 * border. Gray box: these are vanilla biomes standing in until each region gets its own.
 */
public record RegionPalette(HolderSet<Biome> land, Holder<Biome> peaks, Holder<Biome> river, Holder<Biome> ocean) {
    public static final Codec<RegionPalette> CODEC = RecordCodecBuilder.create(i -> i.group(
                    Biome.LIST_CODEC.fieldOf("land").forGetter(RegionPalette::land),
                    Biome.CODEC.fieldOf("peaks").forGetter(RegionPalette::peaks),
                    Biome.CODEC.fieldOf("river").forGetter(RegionPalette::river),
                    Biome.CODEC.fieldOf("ocean").forGetter(RegionPalette::ocean))
            .apply(i, RegionPalette::new));

    public Stream<Holder<Biome>> all() {
        return Stream.concat(land.stream(), Stream.of(peaks, river, ocean));
    }

    public boolean contains(Holder<Biome> biome) {
        return biome.unwrapKey().map(key -> all().anyMatch(b -> b.is(key))).orElse(false);
    }
}
