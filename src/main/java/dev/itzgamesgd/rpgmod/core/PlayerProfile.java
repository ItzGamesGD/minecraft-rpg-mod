package dev.itzgamesgd.rpgmod.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * One player's RPG profile (decision 0016): the one place every feature keeps what it knows about a player. It holds
 * only what is in use now, the picked class and progress flags, and grows a field when a feature needs one (level,
 * stats, skill slots). Saved with {@code version} so a later shape can read an older one.
 *
 * @param classId the class picked on the class selection screen, a file name under {@code data/rpgmod/classes/}
 * @param flags   progress flags such as {@link #STARTER_KIT}, as namespaced ids
 */
public record PlayerProfile(Optional<String> classId, Set<String> flags) {
    /** The profile shape this code writes. Raise it, and convert older shapes in {@link #CODEC}, when a field changes. */
    public static final int VERSION = 1;
    /** Set once the player got their class's starter kit, so it is never handed out twice. */
    public static final String STARTER_KIT = "rpgmod:starter_kit";

    public static final PlayerProfile EMPTY = new PlayerProfile(Optional.empty(), Set.of());

    public static final Codec<PlayerProfile> CODEC = RecordCodecBuilder.create(i -> i.group(
                    Codec.INT.optionalFieldOf("version", VERSION).forGetter(p -> VERSION),
                    Codec.STRING.optionalFieldOf("class").forGetter(PlayerProfile::classId),
                    Codec.STRING.listOf().optionalFieldOf("flags", List.of()).forGetter(p -> new ArrayList<>(p.flags())))
            .apply(i, (version, classId, flags) -> new PlayerProfile(classId, new TreeSet<>(flags))));

    public PlayerProfile {
        flags = Set.copyOf(new TreeSet<>(flags));
    }

    public boolean hasFlag(String flag) {
        return flags.contains(flag);
    }

    public PlayerProfile withClass(String id) {
        return new PlayerProfile(Optional.of(id), flags);
    }

    public PlayerProfile withFlag(String flag) {
        Set<String> more = new TreeSet<>(flags);
        more.add(flag);
        return new PlayerProfile(classId, more);
    }
}
