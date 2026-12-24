package dev.itzgamesgd.rpgmod.core.profile;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.ExtraCodecs;

/**
 * One player's RPG profile, core 1 of decision 0018: the one place every feature keeps player state. State that more
 * than one feature reads is a field here; state of a single feature goes into its own {@link ProfileSection}.
 * Saved with {@code version} so a later shape can read an older one.
 *
 * @param classId  the class picked on the class selection screen, a file name under {@code data/rpgmod/classes/}
 * @param kitGiven whether the player got their class's starter kit; it is never handed out twice
 * @param money    what the player can pay with, never negative
 * @param unlocks  names of things the player has opened for good, for example {@code weapon_max}
 * @param sections what single features keep, by section id; read with {@link #section}
 */
public record PlayerProfile(Optional<String> classId, boolean kitGiven, int money, Set<String> unlocks,
                            Map<String, Tag> sections) {
    /** The profile shape this code writes. 2 added money, unlocks and sections; 1 reads as having none of them. */
    public static final int VERSION = 2;

    public static final PlayerProfile EMPTY = new PlayerProfile(Optional.empty(), false, 0, Set.of(), Map.of());

    public static final Codec<PlayerProfile> CODEC = RecordCodecBuilder.create(i -> i.group(
                    // Always written; optionalFieldOf with a default would leave it out when it equals the default.
                    Codec.INT.optionalFieldOf("version").forGetter(p -> Optional.of(VERSION)),
                    Codec.STRING.optionalFieldOf("class").forGetter(PlayerProfile::classId),
                    Codec.BOOL.optionalFieldOf("kit_given", false).forGetter(PlayerProfile::kitGiven),
                    ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("money", 0).forGetter(PlayerProfile::money),
                    Codec.STRING.listOf().optionalFieldOf("unlocks", List.of()).forGetter(p -> List.copyOf(new TreeSet<>(p.unlocks))),
                    Codec.unboundedMap(Codec.STRING, ExtraCodecs.NBT).optionalFieldOf("sections", Map.of()).forGetter(PlayerProfile::sections))
            .apply(i, (version, classId, kitGiven, money, unlocks, sections) ->
                    new PlayerProfile(classId, kitGiven, money, Set.copyOf(unlocks), sections)));

    public PlayerProfile {
        if (money < 0) throw new IllegalArgumentException("money cannot be negative: " + money);
        unlocks = Set.copyOf(unlocks);
        sections = Map.copyOf(sections);
    }

    public PlayerProfile withClass(String id) {
        return new PlayerProfile(Optional.of(id), kitGiven, money, unlocks, sections);
    }

    /** Forgets the class and its kit and keeps the rest. */
    public PlayerProfile withoutClass() {
        return new PlayerProfile(Optional.empty(), false, money, unlocks, sections);
    }

    public PlayerProfile withKitGiven(boolean given) {
        return new PlayerProfile(classId, given, money, unlocks, sections);
    }

    public PlayerProfile withMoney(int amount) {
        return new PlayerProfile(classId, kitGiven, amount, unlocks, sections);
    }

    /** Adds money and stops at the largest number there is instead of running over. */
    public PlayerProfile addMoney(int amount) {
        if (amount < 0) throw new IllegalArgumentException("cannot add negative money: " + amount);
        return withMoney((int) Math.min(Integer.MAX_VALUE, (long) money + amount));
    }

    public PlayerProfile withUnlock(String name) {
        Set<String> more = new TreeSet<>(unlocks);
        more.add(name);
        return new PlayerProfile(classId, kitGiven, money, more, sections);
    }

    /** For operators who close something again; the game itself never takes an unlock away. */
    public PlayerProfile withoutUnlock(String name) {
        Set<String> fewer = new TreeSet<>(unlocks);
        fewer.remove(name);
        return new PlayerProfile(classId, kitGiven, money, fewer, sections);
    }

    /** The feature's own state. Throws if it cannot be read, so a broken save is noticed and not overwritten. */
    public <T> T section(ProfileSection<T> section) {
        Tag saved = sections.get(section.id());
        if (saved == null) return section.empty();
        return section.codec().parse(NbtOps.INSTANCE, saved)
                .getOrThrow(error -> new IllegalStateException("profile section " + section.id() + ": " + error));
    }

    public <T> PlayerProfile withSection(ProfileSection<T> section, T value) {
        Map<String, Tag> changed = new HashMap<>(sections);
        if (value.equals(section.empty())) {
            changed.remove(section.id());
        } else {
            changed.put(section.id(), section.codec().encodeStart(NbtOps.INSTANCE, value)
                    .getOrThrow(error -> new IllegalStateException("profile section " + section.id() + ": " + error)));
        }
        return new PlayerProfile(classId, kitGiven, money, unlocks, changed);
    }
}
