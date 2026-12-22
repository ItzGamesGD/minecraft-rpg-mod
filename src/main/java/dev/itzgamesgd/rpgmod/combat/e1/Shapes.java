package dev.itzgamesgd.rpgmod.combat.e1;

/**
 * Flat (x, z) hit shapes. Yaw follows Minecraft: 0 faces +z, 90 faces -x, so forward is (-sin, cos).
 * {@code targetRadius} widens each shape by the target's half width. Plain Java.
 */
public final class Shapes {
    private Shapes() {
    }

    public static double forwardX(float yawDegrees) {
        return -Math.sin(Math.toRadians(yawDegrees));
    }

    public static double forwardZ(float yawDegrees) {
        return Math.cos(Math.toRadians(yawDegrees));
    }

    /** Yaw that faces from (ox, oz) toward (tx, tz). */
    public static float yawToward(double ox, double oz, double tx, double tz) {
        return (float) Math.toDegrees(Math.atan2(-(tx - ox), tz - oz));
    }

    /** A box starting at the origin and reaching {@code length} ahead, {@code halfWidth} to each side. */
    public static boolean inLine(double ox, double oz, float yaw, double px, double pz, double length,
            double halfWidth, double targetRadius) {
        double fx = forwardX(yaw);
        double fz = forwardZ(yaw);
        double dx = px - ox;
        double dz = pz - oz;
        double ahead = dx * fx + dz * fz;
        double side = Math.abs(dx * fz - dz * fx);
        return ahead >= -targetRadius && ahead <= length + targetRadius && side <= halfWidth + targetRadius;
    }

    /** A circle of {@code radius} centred {@code offset} ahead of the origin. */
    public static boolean inCircleAhead(double ox, double oz, float yaw, double px, double pz, double offset,
            double radius, double targetRadius) {
        double cx = ox + forwardX(yaw) * offset;
        double cz = oz + forwardZ(yaw) * offset;
        return Math.hypot(px - cx, pz - cz) <= radius + targetRadius;
    }

    /** A wedge of {@code range} that opens {@code halfAngleDegrees} to each side of forward. */
    public static boolean inCone(double ox, double oz, float yaw, double px, double pz, double range,
            double halfAngleDegrees, double targetRadius) {
        double dx = px - ox;
        double dz = pz - oz;
        double distance = Math.hypot(dx, dz);
        if (distance > range + targetRadius) {
            return false;
        }
        if (distance <= targetRadius) {
            return true;
        }
        double cos = (dx * forwardX(yaw) + dz * forwardZ(yaw)) / distance;
        double angle = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, cos))));
        double widen = Math.toDegrees(Math.atan2(targetRadius, distance));
        return angle <= halfAngleDegrees + widen;
    }

    /** Whether an elite attack shape placed at the origin facing {@code yaw} covers the point. */
    public static boolean covers(E1Config.AttackShape shape, double ox, double oz, float yaw, double px, double pz,
            double targetRadius) {
        return switch (shape.type()) {
            case LINE -> inLine(ox, oz, yaw, px, pz, shape.length(), shape.halfWidth(), targetRadius);
            case CIRCLE -> inCircleAhead(ox, oz, yaw, px, pz, shape.offset(), shape.radius(), targetRadius);
        };
    }

    /**
     * Pulls the point back inside the disc of radius {@code limit} around the center, keeping its direction.
     * Returns {x, z}.
     */
    public static double[] clampToDisc(double x, double z, double centerX, double centerZ, double limit) {
        double dx = x - centerX;
        double dz = z - centerZ;
        double fromCenter = Math.hypot(dx, dz);
        if (fromCenter <= limit || fromCenter == 0) {
            return new double[] {x, z};
        }
        return new double[] {centerX + dx / fromCenter * limit, centerZ + dz / fromCenter * limit};
    }
}
