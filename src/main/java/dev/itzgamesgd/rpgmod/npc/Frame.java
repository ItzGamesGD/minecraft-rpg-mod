package dev.itzgamesgd.rpgmod.npc;

import dev.itzgamesgd.rpgmod.core.PlaceLookup;
import java.util.OptionalDouble;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Where a plan lies in the world: north up, front south, and nothing mirrored (decision 0081).
 *
 * @param middle its {@code [0, 0]}
 * @param turn   by how many degrees clockwise it was turned
 * @param flat   whether everything stands as high as the middle, or on the ground where it is
 * @param mirror whether left and right are swapped, for what found its room on the other side of a road
 */
record Frame(ServerLevel level, Vec3 middle, float turn, boolean flat, boolean mirror) {
    static Frame of(ServerLevel level, PlaceLookup.Anchor anchor, double height, boolean flat) {
        return new Frame(level, Vec3.atBottomCenterOf(anchor.column(0, 0)).with(net.minecraft.core.Direction.Axis.Y, height), anchor.yaw(0), flat, false);
    }

    /** Beside a road, as if it ran north from there. */
    static Frame beside(ServerLevel level, Road road, double at, double side, double height, boolean mirror) {
        Vec3 there = road.beside(at, side);
        return new Frame(level, new Vec3(there.x, height, there.z), Road.yaw(road.ahead(at)) - 180, false, mirror);
    }

    Vec3 at(Act.Spot spot) {
        double angle = Math.toRadians(turn);
        double right = mirror ? -spot.x() : spot.x();
        double x = middle.x + right * Math.cos(angle) - spot.z() * Math.sin(angle);
        double z = middle.z + right * Math.sin(angle) + spot.z() * Math.cos(angle);
        return new Vec3(x, height(x, z), z);
    }

    /** How high what belongs to the plan is there. */
    double height(double x, double z) {
        return flat ? middle.y : ground(x, z).orElse(middle.y);
    }

    /** As high as someone would stand there, if anyone can. */
    OptionalDouble ground(double x, double z) {
        return Ground.at(level, BlockPos.containing(x, middle.y, z), middle.y).map(spot -> OptionalDouble.of(spot.y)).orElse(OptionalDouble.empty());
    }

    float yaw(float yaw) {
        return (mirror ? -yaw : yaw) + turn;
    }
}
