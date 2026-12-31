package dev.itzgamesgd.rpgmod.client.combat.fight;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A square of ground on which a picture lies, piece by piece as high as each block is (decision 0102). */
final class Floor {
    private static final double OVER = 0.02;

    /** From one corner to the other and how high, all seen from the middle. */
    private record Piece(double fromX, double fromZ, double toX, double toZ, double y) {
    }

    private final List<Piece> pieces = new ArrayList<>();
    private final double half;
    private final int turned;

    /**
     * @param half   how far it goes to each side of its middle
     * @param turned any number: a picture lies in one of eight ways, so that not all of them look alike
     */
    Floor(ClientLevel level, Vec3 at, double half, int turned) {
        this.half = half;
        this.turned = Math.floorMod(turned, 8);
        for (int x = Mth.floor(at.x - half); x < at.x + half; x++) {
            for (int z = Mth.floor(at.z - half); z < at.z + half; z++) {
                Piece piece = new Piece(Math.max(x - at.x, -half), Math.max(z - at.z, -half), Math.min(x + 1 - at.x, half), Math.min(z + 1 - at.z, half),
                        GroundMarks.ground(level, x + 0.5, at.y, z + 0.5) - at.y + OVER);
                double near = Math.hypot(Math.max(0, Math.max(piece.fromX, -piece.toX)), Math.max(0, Math.max(piece.fromZ, -piece.toZ)));
                if (near < half && !Double.isNaN(piece.y)) pieces.add(piece);
            }
        }
    }

    /** @param over a little more above the ground, for one that lies over another */
    void lay(Brush brush, String look, int frame, double over) {
        double wide = 1.0 / Pictures.frames(look);
        for (Piece piece : pieces) {
            corner(brush, piece.fromX, piece.y + over, piece.fromZ, frame, wide);
            corner(brush, piece.fromX, piece.y + over, piece.toZ, frame, wide);
            corner(brush, piece.toX, piece.y + over, piece.toZ, frame, wide);
            corner(brush, piece.toX, piece.y + over, piece.fromZ, frame, wide);
            brush.picture();
        }
    }

    private void corner(Brush brush, double x, double y, double z, int frame, double wide) {
        double u = (x + half) / (2 * half);
        double v = (z + half) / (2 * half);
        if ((turned & 1) != 0) u = 1 - u;
        if ((turned & 2) != 0) v = 1 - v;
        brush.at(x, y, z, (frame + ((turned & 4) != 0 ? v : u)) * wide, (turned & 4) != 0 ? u : v);
    }

    /** The ground shines, most in the middle. */
    void shine(Brush brush, int color, double strength) {
        for (Piece piece : pieces) {
            brush.to(piece.fromX, piece.y, piece.fromZ, strength * bright(piece.fromX, piece.fromZ)).to(piece.fromX, piece.y, piece.toZ, strength * bright(piece.fromX, piece.toZ))
                    .to(piece.toX, piece.y, piece.toZ, strength * bright(piece.toX, piece.toZ)).to(piece.toX, piece.y, piece.fromZ, strength * bright(piece.toX, piece.fromZ)).fill(color);
        }
    }

    private double bright(double x, double z) {
        return Math.max(0, 1 - Math.hypot(x, z) / half);
    }
}
