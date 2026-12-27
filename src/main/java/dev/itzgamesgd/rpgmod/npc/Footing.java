package dev.itzgamesgd.rpgmod.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Keeps a cart and its horse on the ground of a road: over a step they go up and down smoothly (decision 0071). */
final class Footing {
    private final ServerLevel level;
    private final Road road;
    private double height;
    private double horseHeight;

    Footing(ServerLevel level, Road road, double at) {
        this.level = level;
        this.road = road;
        height = ground(road.at(at), Double.NaN);
        horseHeight = height;
    }

    double height() {
        return height;
    }

    /** The ground there, or the cart's own height where it is far off. */
    double ground(Vec3 at) {
        return ground(at, height);
    }

    private double ground(Vec3 at, double before) {
        BlockPos column = BlockPos.containing(at);
        double here = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
        return !Double.isNaN(before) && Math.abs(here - before) > 6 ? before : here;
    }

    /** Where a cart stands that is so many blocks along. */
    Vec3 middle(double at) {
        return road.at(at).add(0, height, 0);
    }

    void put(Cart cart, double at) {
        Vec3 middle = road.at(at);
        Vec3 pulls = road.at(at + Cart.reins());
        double wanted = (ground(middle) + ground(road.at(at + 1)) + ground(road.at(at - 1))) / 3;
        height += Mth.clamp(wanted - height, -0.14, 0.14);
        horseHeight += Mth.clamp(ground(pulls, horseHeight) - horseHeight, -0.2, 0.2);
        float pitch = (float) Mth.clamp(Math.toDegrees(Math.atan2(height - horseHeight, Cart.reins())), -14, 14);
        cart.put(new Vec3(middle.x, height, middle.z), Road.yaw(pulls.subtract(road.at(at - 1))), pitch, new Vec3(pulls.x, horseHeight, pulls.z), Road.yaw(road.ahead(at + Cart.reins())));
    }
}
