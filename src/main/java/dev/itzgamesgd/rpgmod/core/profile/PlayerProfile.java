package dev.itzgamesgd.rpgmod.core.profile;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;

/**
 * One player's RPG profile, core 1 of decision 0018: the one place every feature keeps the player state that more than
 * one feature reads. It holds only what is in use now (decision 0017: the picked class and whether its starter kit was
 * given) and gains a field when a feature first needs one (flags, counters, level, skill slots, feature sections).
 * Saved with {@code version} so a later shape can read an older one.
 *
 * @param classId  the class picked on the class selection screen, a file name under {@code data/rpgmod/classes/}
 * @param kitGiven whether the player got their class's starter kit; it is never handed out twice
 */
public record PlayerProfile(Optional<String> classId, boolean kitGiven) {
    /** The profile shape this code writes. Raise it, and convert older shapes in {@link #CODEC}, when a field changes. */
    public static final int VERSION = 1;

    public static final PlayerProfile EMPTY = new PlayerProfile(Optional.empty(), false);

    public static final Codec<PlayerProfile> CODEC = RecordCodecBuilder.create(i -> i.group(
                    // Always written; optionalFieldOf with a default would leave it out when it equals the default.
                    Codec.INT.optionalFieldOf("version").forGetter(p -> Optional.of(VERSION)),
                    Codec.STRING.optionalFieldOf("class").forGetter(PlayerProfile::classId),
                    Codec.BOOL.optionalFieldOf("kit_given", false).forGetter(PlayerProfile::kitGiven))
            .apply(i, (version, classId, kitGiven) -> new PlayerProfile(classId, kitGiven))); // no older shape yet

    public PlayerProfile withClass(String id) {
        return new PlayerProfile(Optional.of(id), kitGiven);
    }

    public PlayerProfile withKitGiven(boolean given) {
        return new PlayerProfile(classId, given);
    }
}
