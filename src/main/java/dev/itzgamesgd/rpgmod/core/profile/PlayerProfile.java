package dev.itzgamesgd.rpgmod.core.profile;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.item.Currencies;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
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
 * @param money    what the player can pay with, by currency; only what there is any of
 * @param unlocks  names of things the player has opened for good, for example {@code weapon_max}
 * @param sections what single features keep, by section id; read with {@link #section}
 */
public record PlayerProfile(Optional<String> classId, boolean kitGiven, Map<String, Integer> money, Set<String> unlocks,
                            Map<String, Tag> sections) {
    /**
     * The profile shape this code writes. 2 added money, unlocks and sections; 1 reads as having none of them. 3 has a
     * number for each currency; the one number of 2 is gold.
     */
    public static final int VERSION = 3;

    public static final PlayerProfile EMPTY = new PlayerProfile(Optional.empty(), false, Map.of(), Set.of(), Map.of());

    private static final Codec<Map<String, Integer>> MONEY = Codec.either(ExtraCodecs.NON_NEGATIVE_INT, Codec.unboundedMap(Codec.STRING, ExtraCodecs.NON_NEGATIVE_INT))
            .xmap(either -> either.map(gold -> Map.of(Currencies.GOLD, gold), money -> money), Either::right);

    public static final Codec<PlayerProfile> CODEC = RecordCodecBuilder.create(i -> i.group(
                    // Always written; optionalFieldOf with a default would leave it out when it equals the default.
                    Codec.INT.optionalFieldOf("version").forGetter(p -> Optional.of(VERSION)),
                    Codec.STRING.optionalFieldOf("class").forGetter(PlayerProfile::classId),
                    Codec.BOOL.optionalFieldOf("kit_given", false).forGetter(PlayerProfile::kitGiven),
                    MONEY.optionalFieldOf("money", Map.of()).forGetter(PlayerProfile::money),
                    Codec.STRING.listOf().optionalFieldOf("unlocks", List.of()).forGetter(p -> List.copyOf(new TreeSet<>(p.unlocks))),
                    Codec.unboundedMap(Codec.STRING, ExtraCodecs.NBT).optionalFieldOf("sections", Map.of()).forGetter(PlayerProfile::sections))
            .apply(i, (version, classId, kitGiven, money, unlocks, sections) ->
                    new PlayerProfile(classId, kitGiven, money, Set.copyOf(unlocks), sections)));

    public PlayerProfile {
        Map<String, Integer> some = new TreeMap<>();
        money.forEach((currency, amount) -> {
            if (amount < 0) throw new IllegalArgumentException("money cannot be negative: " + amount + " " + currency);
            if (amount > 0) some.put(currency, amount);
        });
        money = Collections.unmodifiableMap(some);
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

    public int money(String currency) {
        return money.getOrDefault(currency, 0);
    }

    public PlayerProfile withMoney(String currency, int amount) {
        Map<String, Integer> changed = new TreeMap<>(money);
        changed.put(currency, amount);
        return new PlayerProfile(classId, kitGiven, changed, unlocks, sections);
    }

    /** Adds money, or takes it if the number is negative, and stops at the largest number there is instead of running over. */
    public PlayerProfile addMoney(String currency, int amount) {
        return withMoney(currency, (int) Math.min(Integer.MAX_VALUE, (long) money(currency) + amount));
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
