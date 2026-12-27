package dev.itzgamesgd.rpgmod.npc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.phys.Vec3;

/** Takes a figure along a way, a step each tick: figures have no legs of their own (decisions 0057 and 0070). */
final class Walker {
    private final List<Vec3> way = new ArrayList<>();

    boolean idle() {
        return way.isEmpty();
    }

    int left() {
        return way.size();
    }

    void stop() {
        way.clear();
    }

    /** Looks for the way there on foot. It stays idle if there is none. */
    void go(Mannequin figure, Vec3 to) {
        way.clear();
        way.addAll(Ground.way((ServerLevel) figure.level(), figure.position(), to).steps());
    }

    /** The same by way of all of these, without those nobody can walk to. */
    void go(Mannequin figure, List<Vec3> through) {
        way.clear();
        for (Vec3 to : through) {
            Ground.Way leg = Ground.way((ServerLevel) figure.level(), way.isEmpty() ? figure.position() : way.getLast(), to);
            if (leg.whole()) way.addAll(leg.steps());
        }
        if (way.isEmpty() && !through.isEmpty()) go(figure, through.getLast());
    }

    /** One tick along the way, so many blocks. False if there is none left. */
    boolean walk(Mannequin figure, double speed) {
        if (way.isEmpty()) return false;
        Vec3 at = figure.position();
        double left = speed;
        double height = at.y;
        while (!way.isEmpty() && left > 0) {
            Vec3 to = way.getFirst();
            double flat = Math.hypot(to.x - at.x, to.z - at.z);
            height = to.y;
            if (flat <= left) {
                way.removeFirst();
                at = to;
                left -= Math.max(flat, 0.001);
            } else {
                at = at.add((to.x - at.x) / flat * left, 0, (to.z - at.z) / flat * left);
                left = 0;
            }
        }
        double y = height > figure.getY() ? Math.min(height, figure.getY() + 0.35) : Math.max(height, figure.getY() - 0.45);
        float facing = Mth.approachDegrees(figure.getYRot(), Figures.toward(figure, at.x, at.z), 25);
        figure.setPose(Pose.STANDING);
        figure.snapTo(at.x, y, at.z, facing, 0);
        figure.setYHeadRot(facing);
        return true;
    }
}
