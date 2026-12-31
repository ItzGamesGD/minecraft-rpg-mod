package dev.itzgamesgd.rpgmod.client.combat.fight;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

/** Puts quads somewhere in the world: of plain light, or with a piece of a picture ({@link Pictures}). */
final class Brush {
    private static final int WHITE = 0xFFFFFF;
    /** Nearer to the eyes than the first nothing is seen of it, and beyond the second all of it. */
    private static final float BLIND = 0.35F;
    private static final float CLEAR = 1.3F;

    private final PoseStack.Pose pose;
    private final VertexConsumer buffer;
    private final Matrix4f place;
    private final Vector3f corner = new Vector3f();
    private final float[] corners = new float[16];
    private final float[] piece = new float[24];
    private final double far;
    private float nearer = 1;
    private float clear = 1;
    /** So near to the eyes nothing is seen of a picture's corner, and from twice as far and a little more on all of it. */
    private float thins;
    private int drawn;

    /** @param at where its middle is, seen from the camera */
    Brush(PoseStack.Pose pose, VertexConsumer buffer, Vec3 at) {
        this.pose = pose;
        this.buffer = buffer;
        place = new Matrix4f().translation((float) at.x, (float) at.y, (float) at.z);
        far = at.length();
    }

    private Brush(PoseStack.Pose pose, VertexConsumer buffer, double far, Matrix4f place) {
        this.pose = pose;
        this.buffer = buffer;
        this.far = far;
        this.place = place;
    }

    /** The same size, or smaller if that would fill the whole picture from this near. */
    double fits(double size) {
        return Math.min(size, 0.36 * far);
    }

    /** From here on ahead is where someone looks who has turned like this, and left is along x. */
    Brush facing(float yaw, float pitch, float tilt) {
        place.rotateY(-yaw * Mth.DEG_TO_RAD).rotateX(pitch * Mth.DEG_TO_RAD).rotateZ(-tilt * Mth.DEG_TO_RAD);
        return this;
    }

    /** Another one at the same place, turned as this one is. */
    Brush copy() {
        Brush other = new Brush(pose, buffer, far, new Matrix4f(place));
        other.nearer = nearer;
        other.clear = clear;
        other.thins = thins;
        return other;
    }

    /** From here on its middle is there. */
    Brush move(double x, double y, double z) {
        place.translate((float) x, (float) y, (float) z);
        return this;
    }

    /** From here on its middle is that much farther ahead. */
    Brush ahead(double blocks) {
        place.translate(0, 0, (float) blocks);
        return this;
    }

    /** It looks the same, but nothing that is farther away than this share of its own distance can cover it. */
    Brush before(float share) {
        nearer = share;
        return this;
    }

    /** From here on this much is seen of every corner of a picture, from 0 to 1. */
    Brush clear(double how) {
        clear = Mth.clamp((float) how, 0, 1);
        return this;
    }

    /** From here on whatever of its pictures comes nearer to the eyes than this many blocks is lost to them, and gets clearer before that. */
    Brush thins(double blocks) {
        thins = (float) blocks;
        return this;
    }

    /** From here on x and y lie flat on the screen. */
    Brush towards(Quaternionfc camera) {
        place.rotate(camera);
        return this;
    }

    /** The next corner of a quad; with the fourth it is drawn, from both sides. */
    Brush to(double x, double y, double z, double strength) {
        corners[drawn++] = (float) x;
        corners[drawn++] = (float) y;
        corners[drawn++] = (float) z;
        corners[drawn++] = (float) strength;
        return this;
    }

    void fill(int color) {
        if (drawn != 16) throw new IllegalStateException("a quad has four corners");
        drawn = 0;
        for (int i = 0; i < 4; i++) vertex(i, color);
        for (int i = 3; i >= 0; i--) vertex(i, color);
    }

    /** The next corner of a quad with a picture, and which spot of the picture is there, from 0 to 1. */
    Brush at(double x, double y, double z, double u, double v) {
        for (double one : new double[] {x, y, z, u, v, clear}) piece[drawn++] = (float) one;
        return this;
    }

    void picture() {
        if (drawn != 24) throw new IllegalStateException("a quad has four corners");
        drawn = 0;
        // Its colors stay as they were painted. What is too near to the eyes is left out as a whole, since there are no half clear spots in it.
        for (int i = 0; i < 4; i++) painted(i);
        for (int i = 3; i >= 0; i--) painted(i);
    }

    private void painted(int i) {
        painted(i, 0, 1, 0);
    }

    private void painted(int i, float nx, float ny, float nz) {
        place.transformPosition(piece[6 * i], piece[6 * i + 1], piece[6 * i + 2], corner);
        float seen = thins == 0 ? 1 : Mth.clamp((corner.length() - thins) / (1.4F * thins), 0, 1);
        buffer.addVertex(pose, corner.x * nearer, corner.y * nearer, corner.z * nearer).setColor(255, 255, 255, Math.round(255 * seen * piece[6 * i + 5])).setUv(piece[6 * i + 3], piece[6 * i + 4])
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, nx, ny, nz);
    }

    /** One side of something solid, its corners against the clock as seen from outside. It is as bright as the way it looks. */
    private void side() {
        if (drawn != 24) throw new IllegalStateException("a side has four corners");
        drawn = 0;
        Vector3f across = new Vector3f(piece[6], piece[7], piece[8]).sub(piece[0], piece[1], piece[2]);
        Vector3f up = new Vector3f(piece[18], piece[19], piece[20]).sub(piece[0], piece[1], piece[2]);
        Vector3f out = place.transformDirection(across.cross(up)).normalize();
        for (int i = 0; i < 4; i++) painted(i, out.x, out.y, out.z);
    }

    /**
     * Something solid whose cross-sections lie one over the other: their heights, and how far each goes from the middle.
     *
     * @param kind which piece of the picture is on it, of {@link Pictures#CRYSTALS}
     */
    private void solid(int sides, double[] high, double[] far, double turned, int kind) {
        double wide = 1.0 / Pictures.CRYSTALS;
        double top = high[high.length - 1];
        for (int i = 0; i < sides; i++) {
            // The other way around, or its sides would look inward.
            double a = turned - i * 2 * Math.PI / sides;
            double b = turned - (i + 1) * 2 * Math.PI / sides;
            double left = Math.floorMod(kind + i, Pictures.CRYSTALS) * wide;
            for (int k = 0; k + 1 < high.length; k++) {
                at(Math.cos(a) * far[k], high[k], Math.sin(a) * far[k], left, 1 - high[k] / top).at(Math.cos(b) * far[k], high[k], Math.sin(b) * far[k], left + wide, 1 - high[k] / top)
                        .at(Math.cos(b) * far[k + 1], high[k + 1], Math.sin(b) * far[k + 1], left + wide, 1 - high[k + 1] / top).at(Math.cos(a) * far[k + 1], high[k + 1], Math.sin(a) * far[k + 1], left, 1 - high[k + 1] / top).side();
            }
        }
    }

    /** A crystal that goes from here along that way, as long as it. */
    void spike(Vec3 way, double half, int kind) {
        double long_ = way.length();
        place.rotate(new Quaternionf().rotationTo(0, 1, 0, (float) (way.x / long_), (float) (way.y / long_), (float) (way.z / long_)));
        solid(5, new double[] {0, 0.3 * long_, long_}, new double[] {0.8 * half, half, 0.05 * half}, kind, kind);
    }

    /** A block of ice around somebody who stands here. */
    void block(double wide, double high, int kind) {
        solid(7, new double[] {0, 0.62 * high, 0.9 * high, high}, new double[] {0.95 * wide, 1.05 * wide, 0.72 * wide, 0.05 * wide}, kind, kind);
    }

    private void vertex(int i, int color) {
        place.transformPosition(corners[4 * i], corners[4 * i + 1], corners[4 * i + 2], corner);
        float strength = Mth.clamp(corners[4 * i + 3], 0, 1) * Mth.clamp((corner.length() - BLIND) / (CLEAR - BLIND), 0, 1);
        buffer.addVertex(pose, corner.x * nearer, corner.y * nearer, corner.z * nearer).setColor(color >> 16 & 255, color >> 8 & 255, color & 255, Math.round(255 * strength));
    }

    /** A thin ray flat on the screen, from one distance to another, widest near its beginning. */
    void ray(double angle, double from, double to, double wide, int color, double strength) {
        double x = Math.cos(angle);
        double y = Math.sin(angle);
        double widest = from + (to - from) * 0.25;
        to(x * from, y * from, 0, strength).to(x * widest - y * wide, y * widest + x * wide, 0, strength * 0.6)
                .to(x * to, y * to, 0, 0).to(x * widest + y * wide, y * widest - x * wide, 0, strength * 0.6).fill(color);
    }

    /** A soft round light flat on the screen. */
    void glow(double radius, int color, double strength) {
        int parts = 8;
        for (int i = 0; i < parts; i++) {
            double a = 2 * Math.PI * i / parts;
            double b = 2 * Math.PI * (i + 0.5) / parts;
            double c = 2 * Math.PI * (i + 1) / parts;
            to(0, 0, 0, strength).to(Math.cos(a) * radius, Math.sin(a) * radius, 0, 0).to(Math.cos(b) * radius, Math.sin(b) * radius, 0, 0)
                    .to(Math.cos(c) * radius, Math.sin(c) * radius, 0, 0).fill(color);
        }
    }

    /** A ring flat on the screen, sharp on its outside. */
    void ring(double radius, double wide, int color, double strength) {
        int parts = 28;
        for (int i = 0; i < parts; i++) {
            double a = 2 * Math.PI * i / parts;
            double b = 2 * Math.PI * (i + 1) / parts;
            double in = Math.max(0, radius - wide);
            to(Math.cos(a) * radius, Math.sin(a) * radius, 0, strength).to(Math.cos(b) * radius, Math.sin(b) * radius, 0, strength)
                    .to(Math.cos(b) * in, Math.sin(b) * in, 0, 0).to(Math.cos(a) * in, Math.sin(a) * in, 0, 0).fill(color);
        }
    }

    /** Nearer to white by that much. */
    static int lighter(int color, float how) {
        int mixed = 0;
        for (int shift = 16; shift >= 0; shift -= 8) mixed |= Math.round(Mth.lerp(how, color >> shift & 255, WHITE >> shift & 255)) << shift;
        return mixed;
    }

    /** Fast at first. */
    static float out(float t) {
        t = 1 - Mth.clamp(t, 0, 1);
        return 1 - t * t * t;
    }
}
