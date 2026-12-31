package dev.itzgamesgd.rpgmod.gear.smithing;

import com.mojang.serialization.Codec;
import dev.itzgamesgd.rpgmod.core.profile.ProfileSection;
import java.util.EnumMap;
import java.util.Map;

/** How far each piece of a player's class armor has come (decision 0096). Kept in the profile like the weapon; the items only show it. A piece that is not named is new. */
public record ArmorState(Map<Piece, WeaponState> pieces) {
    public static final ArmorState NEW = new ArmorState(Map.of());

    public static final Codec<ArmorState> CODEC = Codec.unboundedMap(Piece.CODEC, WeaponState.CODEC).xmap(ArmorState::new, ArmorState::pieces);

    public static final ProfileSection<ArmorState> SECTION = new ProfileSection<>("armor", CODEC, NEW);

    public ArmorState {
        pieces = Map.copyOf(pieces);
    }

    public WeaponState of(Piece piece) {
        return pieces.getOrDefault(piece, WeaponState.NEW);
    }

    public ArmorState with(Piece piece, WeaponState state) {
        Map<Piece, WeaponState> next = new EnumMap<>(Piece.class);
        next.putAll(pieces);
        next.put(piece, state);
        return new ArmorState(next);
    }
}
