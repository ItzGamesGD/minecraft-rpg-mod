package dev.itzgamesgd.rpgmod.zone.layout;

/** Which border line of the layout a point is nearest to. Plain Java. */
public enum Border {
    /** The circle around the center region. */
    CENTER,
    /** A line between two neighbouring ring regions. */
    RING,
    /** The outer edge of the map. */
    EDGE
}
