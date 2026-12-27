package dev.itzgamesgd.rpgmod.npc;

import dev.itzgamesgd.rpgmod.core.TrailLookup;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A road as a cart takes it. */
interface Road {
    /** Its middle so many blocks along, without a height. */
    Vec3 at(double along);

    /** Which way it goes there, of length 1. */
    default Vec3 ahead(double along) {
        return at(along + 1.5).subtract(at(along - 1.5)).normalize();
    }

    /** @param side to the right of whoever goes along it, or to the left if negative */
    default Vec3 beside(double along, double side) {
        Vec3 ahead = ahead(along);
        return at(along).add(-ahead.z * side, 0, ahead.x * side);
    }

    static float yaw(Vec3 way) {
        return (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90;
    }

    /** The same road the other way: {@code from} is its start now. */
    static Road back(Road road, double from) {
        return along -> road.at(from - along);
    }

    /** One of the layout's, with the corners between its columns rounded off. */
    static Road of(TrailLookup trails, MinecraftServer server, String trail) {
        return new Trail(trails, server, trail);
    }

    final class Trail implements Road {
        private static final int STEP = 4;
        private final Map<Integer, Vec3> points = new HashMap<>();
        private final TrailLookup trails;
        private final MinecraftServer server;
        private final String id;

        private Trail(TrailLookup trails, MinecraftServer server, String id) {
            this.trails = trails;
            this.server = server;
            this.id = id;
        }

        private Vec3 column(int point) {
            return trails.column(server, id, Math.max(0, point) * STEP, 0).map(at -> new Vec3(at.getX() + 0.5, 0, at.getZ() + 0.5))
                    .orElseGet(() -> points.getOrDefault(point - 1, Vec3.ZERO));
        }

        private Vec3 point(int point) {
            Vec3 known = points.get(point);
            if (known == null) points.put(point, known = column(point - 1).add(column(point).scale(2)).add(column(point + 1)).scale(0.25));
            return known;
        }

        @Override
        public Vec3 at(double along) {
            int point = Mth.floor(along / STEP);
            double t = along / STEP - point;
            Vec3 a = point(point - 1), b = point(point), c = point(point + 1), d = point(point + 2);
            return b.scale(2).add(c.subtract(a).scale(t)).add(a.scale(2).subtract(b.scale(5)).add(c.scale(4)).subtract(d).scale(t * t))
                    .add(b.scale(3).subtract(a).subtract(c.scale(3)).add(d).scale(t * t * t)).scale(0.5);
        }
    }
}
