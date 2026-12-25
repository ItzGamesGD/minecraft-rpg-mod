package dev.itzgamesgd.rpgmod.combat.skill;

import net.minecraft.util.Mth;

/**
 * The ground a blow or its look covers: this far around the player, over this many degrees ahead of them.
 * All around with 360.
 */
record SkillArea(double reach, double angle) {
    /** Whoever is this close is hit whichever way the player looks. */
    private static final double TOUCHING = 0.8;

    /** @param radius half as wide as the one it is about, so its edge counts and not its middle */
    boolean holds(double dx, double dz, float yaw, double radius) {
        double distance = Math.sqrt(dx * dx + dz * dz) - radius;
        if (distance > reach) return false;
        if (angle >= 360 || distance <= TOUCHING) return true;
        double way = Math.toDegrees(Math.atan2(-dx, dz));
        return Math.abs(Mth.wrapDegrees(way - yaw)) <= angle / 2;
    }

    /** The direction of the {@code n}th of {@code count} points spread evenly over it, in degrees as a yaw is. */
    double way(float yaw, int n, int count) {
        double share = angle >= 360 ? (double) n / count : count == 1 ? 0.5 : (double) n / (count - 1);
        return yaw - Math.min(angle, 360) / 2 + share * Math.min(angle, 360);
    }
}
