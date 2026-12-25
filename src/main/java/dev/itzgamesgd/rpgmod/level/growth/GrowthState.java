package dev.itzgamesgd.rpgmod.level.growth;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.Stat;
import dev.itzgamesgd.rpgmod.core.profile.ProfileSection;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.util.ExtraCodecs;

/** How far a player has grown. What each level gives is not saved, so changing {@link GrowthTable} changes everyone. */
record GrowthState(int level, int experience, Map<Stat, Integer> spent) {
    static final GrowthState NEW = new GrowthState(1, 0, Map.of());

    static final Codec<GrowthState> CODEC = RecordCodecBuilder.create(i -> i.group(
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("level", 1).forGetter(GrowthState::level),
            ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("experience", 0).forGetter(GrowthState::experience),
            Codec.unboundedMap(Stat.CODEC, ExtraCodecs.POSITIVE_INT).optionalFieldOf("spent", Map.of()).forGetter(GrowthState::spent))
            .apply(i, GrowthState::new));

    static final ProfileSection<GrowthState> SECTION = new ProfileSection<>("growth", CODEC, NEW);

    GrowthState {
        spent = Map.copyOf(spent);
    }

    int spent(Stat stat) {
        return spent.getOrDefault(stat, 0);
    }

    GrowthState spend(Stat stat) {
        Map<Stat, Integer> more = new EnumMap<>(Stat.class);
        more.putAll(spent);
        more.merge(stat, 1, Integer::sum);
        return new GrowthState(level, experience, more);
    }
}
