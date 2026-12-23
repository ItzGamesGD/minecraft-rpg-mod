package dev.itzgamesgd.rpgmod.zone.layout;

import java.util.Optional;

/**
 * A spot reserved inside a region for a hand-made place (town, resonance tower, boss ground, or a slot kept open for
 * later), so places added later never land on player builds. A place no structure is built on is reserved. The ground
 * of a place is levelled out to its radius and fades into the land around it out to {@code reach} times that. By default
 * that happens when something is built there; {@code level} settles it either way (decision 0016). Plain Java.
 */
public record PlaceSlot(String id, String region, String kind, double along, double depth, int radius, double reach,
                        Facing facing, Optional<Boolean> level) implements Slot {
    public PlaceSlot {
        Slot.check("place", id, along, depth, radius);
        if (reach < 1.0 || reach > 16.0) throw new IllegalArgumentException("place " + id + ": reach must be in [1, 16]");
    }

    /** The land kept for levelling, also while the place is only reserved, so that it can be built on later. */
    @Override
    public double range() {
        return level.orElse(true) ? radius * reach : radius;
    }

    public boolean isLevelled(boolean built) {
        return level.orElse(built);
    }
}
