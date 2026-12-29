package dev.itzgamesgd.rpgmod.gear.enchant;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.itzgamesgd.rpgmod.core.profile.ProfileSection;
import java.util.Optional;

/**
 * The player's weapon enchant, saved in their profile so upgrades, breakthroughs, rune swaps, death and weapon
 * reissues never lose it (decision 0089).
 *
 * @param chosen   id of the enchant currently on the class weapon; an id whose data file was removed is treated as empty
 * @param usedFree whether the one free first enchant has already been used
 */
record EnchantState(Optional<String> chosen, boolean usedFree) {
    static final EnchantState NONE = new EnchantState(Optional.empty(), false);

    static final Codec<EnchantState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("chosen").forGetter(EnchantState::chosen),
            Codec.BOOL.optionalFieldOf("used_free", false).forGetter(EnchantState::usedFree)).apply(i, EnchantState::new));

    static final ProfileSection<EnchantState> SECTION = new ProfileSection<>("enchant", CODEC, NONE);

    EnchantState withChosen(Optional<String> next, boolean freeUsed) {
        return new EnchantState(next, freeUsed);
    }
}
