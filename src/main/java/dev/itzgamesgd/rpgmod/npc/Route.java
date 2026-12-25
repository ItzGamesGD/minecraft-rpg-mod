package dev.itzgamesgd.rpgmod.npc;

import java.util.List;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Where someone is on their way along a line of spots: round and round if it ends where it starts, otherwise there and back. */
final class Route {
    private final List<Vec3> spots;
    private final boolean round;
    /** The spot walked to, and which way along the list. */
    private int next = 1;
    private int step = 1;
    private Vec3 at;
    private int rest;

    /** @param along how far on their way they begin, from 0 to 1, so that not everyone starts at the same end */
    Route(List<Vec3> spots, double along) {
        if (spots.size() < 2) throw new IllegalArgumentException("a way needs two spots");
        this.spots = List.copyOf(spots);
        this.round = spots.getFirst().equals(spots.getLast());
        this.at = spots.getFirst();
        double length = 0;
        for (int i = 1; i < spots.size(); i++) length += spots.get(i).distanceTo(spots.get(i - 1));
        go(length * along);
    }

    Vec3 at() {
        return at;
    }

    /** The way they go now, as a yaw. */
    float yaw() {
        Vec3 way = spots.get(next).subtract(at);
        return (float) Math.toDegrees(Math.atan2(-way.x, way.z));
    }

    /** One tick. At an end, and now and then on the way, they stand for a while; then it is false. */
    boolean walk(double speed, RandomSource random) {
        if (rest > 0) {
            rest--;
            return false;
        }
        if (go(speed)) rest = 40 + random.nextInt(100);
        else if (random.nextInt(600) == 0) rest = 30 + random.nextInt(50);
        return true;
    }

    /** Whether they turned round at an end. */
    private boolean go(double far) {
        while (true) {
            double left = at.distanceTo(spots.get(next));
            if (far < left) {
                at = at.add(spots.get(next).subtract(at).scale(far / left));
                return false;
            }
            far -= left;
            at = spots.get(next);
            next += step;
            if (next >= 0 && next < spots.size()) continue;
            if (round) {
                next = 1;
                continue;
            }
            step = -step;
            next += 2 * step;
            return true;
        }
    }
}
