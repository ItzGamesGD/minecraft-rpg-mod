package dev.itzgamesgd.rpgmod.zone.layout;

/**
 * A spot reserved inside a region for a hand-made place (town, resonance tower, boss ground, or a slot kept open for
 * later), so places added later never land on player builds. Plain Java.
 */
public record PlaceSlot(String id, String region, String kind, double along, double depth, int radius) implements Slot {
    public PlaceSlot {
        Slot.check("place", id, along, depth, radius);
    }
}
