package dev.itzgamesgd.rpgmod.gear.smithing;

import java.util.List;

/** The tiers a piece climbs. */
public interface Ladder {
    List<SmithingTrack.Tier> tiers();

    /** The tier it is of. One above the last, left over from a longer track, counts as the last. */
    default SmithingTrack.Tier tier(WeaponState state) {
        return tiers().get(Math.min(state.tier(), tiers().size() - 1));
    }

    /** What it gives in this state. A crack takes nothing from it (decision 0058). */
    default double amount(WeaponState state) {
        return tier(state).amount(state.level());
    }
}
