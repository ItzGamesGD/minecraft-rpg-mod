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
 * @param owned one of each at most
 * @param set   the one in the armor, always one that is owned
 */
record CoreState(List<String> owned, Optional<String> set) {
    static final CoreState NONE = new CoreState(List.of(), Optional.empty());

    static final Codec<CoreState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().optionalFieldOf("owned", List.of()).forGetter(CoreState::owned),
            Codec.STRING.optionalFieldOf("set").forGetter(CoreState::set)).apply(i, CoreState::new));

    static final ProfileSection<CoreState> SECTION = new ProfileSection<>("cores", CODEC, NONE);

    CoreState {
        owned = owned.stream().distinct().sorted().toList();
        set = set.filter(owned::contains);
    }

    boolean has(String core) {
        return owned.contains(core);
    }

    CoreState with(String core) {
        return new CoreState(Stream.concat(owned.stream(), Stream.of(core)).toList(), set);
    }

    CoreState set(Optional<String> core) {
        return new CoreState(owned, core);
    }
}
