package dev.itzgamesgd.rpgmod.gear.rune;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.profile.ProfileSection;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.util.ExtraCodecs;

/**
 * A player's runes. They are not items, so they take no room and cannot be lost.
 *
 * @param owned  how many of each, the worn one counted; only what there is at least one of
 * @param worn   always one that is owned
 * @param misses kills in a row that could have given a rune and did not; at least one for whoever has thrown away the last
 */
record RuneState(Map<String, Integer> owned, Optional<String> worn, int misses) {
    static final RuneState NONE = new RuneState(Map.of(), Optional.empty(), 0);

    static final Codec<RuneState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, ExtraCodecs.POSITIVE_INT).optionalFieldOf("owned", Map.of()).forGetter(RuneState::owned),
            Codec.STRING.optionalFieldOf("worn").forGetter(RuneState::worn),
            ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("misses", 0).forGetter(RuneState::misses)).apply(i, RuneState::new));

    static final ProfileSection<RuneState> SECTION = new ProfileSection<>("runes", CODEC, NONE);

    RuneState {
        owned = Map.copyOf(owned);
        Map<String, Integer> all = owned;
        worn = worn.filter(all::containsKey);
    }

    int count(String rune) {
        return owned.getOrDefault(rune, 0);
    }

    /** With so many more or fewer of it. Whoever wears the last one that goes wears none afterwards. */
    RuneState add(String rune, int change) {
        Map<String, Integer> changed = new TreeMap<>(owned);
        int count = count(rune) + change;
        if (count > 0) changed.put(rune, count);
        else changed.remove(rune);
        return new RuneState(changed, worn, changed.isEmpty() && begun() ? Math.max(1, misses) : misses);
    }

    /** Whether they have ever had one. */
    boolean begun() {
        return !owned.isEmpty() || misses > 0;
    }

    RuneState wear(Optional<String> rune) {
        return new RuneState(owned, rune, misses);
    }

    RuneState missed(int times) {
        return new RuneState(owned, worn, times);
    }

    /** Two of one become one of the next. If one of the two was worn and none is left, the new one is worn, if it can be. */
    RuneState merge(String two, String into, boolean wearable) {
        boolean wore = worn.filter(two::equals).isPresent() && count(two) == 2;
        RuneState merged = add(two, -2).add(into, 1);
        return wore && wearable ? merged.wear(Optional.of(into)) : merged;
    }
}
