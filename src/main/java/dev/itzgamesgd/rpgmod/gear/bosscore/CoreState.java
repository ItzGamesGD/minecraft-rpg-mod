package dev.itzgamesgd.rpgmod.gear.bosscore;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.profile.ProfileSection;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * A player's cores. Like runes they are not items, so they take no room and cannot be lost.
 *
 * @param owned  one of each at most
 * @param forged those of them the smith has worked into an ornament (decision 0100)
 * @param set    the one in the armor, always one that is forged
 */
record CoreState(List<String> owned, List<String> forged, Optional<String> set) {
    static final CoreState NONE = new CoreState(List.of(), List.of(), Optional.empty());

    static final Codec<CoreState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().optionalFieldOf("owned", List.of()).forGetter(CoreState::owned),
            Codec.STRING.listOf().optionalFieldOf("forged", List.of()).forGetter(CoreState::forged),
            Codec.STRING.optionalFieldOf("set").forGetter(CoreState::set)).apply(i, CoreState::new));

    static final ProfileSection<CoreState> SECTION = new ProfileSection<>("cores", CODEC, NONE);

    CoreState {
        owned = owned.stream().distinct().sorted().toList();
        forged = forged.stream().distinct().sorted().filter(owned::contains).toList();
        set = set.filter(forged::contains);
    }

    boolean has(String core) {
        return owned.contains(core);
    }

    private static List<String> and(List<String> cores, String core) {
        return Stream.concat(cores.stream(), Stream.of(core)).toList();
    }

    CoreState with(String core) {
        return new CoreState(and(owned, core), forged, set);
    }

    CoreState forged(String core) {
        return new CoreState(owned, and(forged, core), set);
    }

    CoreState set(Optional<String> core) {
        return new CoreState(owned, forged, core);
    }
}
