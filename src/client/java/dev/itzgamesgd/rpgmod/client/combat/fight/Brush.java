package dev.itzgamesgd.rpgmod.client.combat.fight;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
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
    private final float[] piece = new float[20];
    private final double far;
    private float nearer = 1;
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
        for (double one : new double[] {x, y, z, u, v}) piece[drawn++] = (float) one;
        return this;
    }

    void picture() {
        if (drawn != 20) throw new IllegalStateException("a quad has four corners");
        drawn = 0;
        // Its colors stay as they were painted. What is too near to the eyes is left out as a whole, since there are no half clear spots in it.
        for (int i = 0; i < 4; i++) painted(i);
        for (int i = 3; i >= 0; i--) painted(i);
    }

    private void painted(int i) {
        place.transformPosition(piece[5 * i], piece[5 * i + 1], piece[5 * i + 2], corner);
        buffer.addVertex(pose, corner.x * nearer, corner.y * nearer, corner.z * nearer).setColor(255, 255, 255, 255).setUv(piece[5 * i + 3], piece[5 * i + 4])
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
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
