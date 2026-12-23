package dev.itzgamesgd.rpgmod.core.profile;

import com.mojang.serialization.Codec;

/**
 * A part of the profile that one feature owns (decision 0018, core 1). The core stores it without knowing what is in
 * it. A new field needs a default in {@code codec}, so profiles saved before it still read.
 *
 * @param empty what a player has before the feature first writes; it is not saved
 */
public record ProfileSection<T>(String id, Codec<T> codec, T empty) {
}
