package dev.itzgamesgd.rpgmod.client.combat.fight;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

/**
 * Puts pictures and light on a held blade, in the measures of its model: sixteenths of a block, the middle of the blade at 0 of
 * x and z. Everything is turned to whoever looks, wherever the hand has it.
 */
final class BladeBrush {
    private static final float MIDDLE = 8;
    private static final float TEXEL = 1F / 16;

    private final boolean window;
    private final Vector3f eye;
    private final Vector3f up;
    private PoseStack.Pose pose;
    private VertexConsumer buffer;

    /** @param place what brings the model before the eyes, which are where nothing is moved or turned; in a window they are far in front of it */
    BladeBrush(Matrix4fc place, boolean window) {
        this.window = window;
        Matrix4f back = new Matrix4f(place).invert();
        eye = window ? back.transformDirection(new Vector3f(0, 0, 1)) : back.transformPosition(new Vector3f()).mul(16).sub(MIDDLE, 0, MIDDLE);
        up = back.transformDirection(new Vector3f(0, window ? -1 : 1, 0)).normalize();
    }

    BladeBrush on(PoseStack.Pose pose, VertexConsumer buffer) {
        this.pose = pose;
        this.buffer = buffer;
        return this;
    }

    /** Which way is up in the world, or in the window, seen from the blade. */
    Vector3f up() {
        return new Vector3f(up);
    }

    /** From there to whoever looks, of length 1. */
    Vector3f towards(Vector3f at) {
        return (window ? new Vector3f(eye) : new Vector3f(eye).sub(at)).normalize();
    }

    /** What lies across something that goes this way, flat before the eyes, as long as that. */
    private Vector3f across(Vector3f at, Vector3f way, float half) {
        Vector3f side = new Vector3f(way).cross(towards(at));
        return side.lengthSquared() < 1.0E-6F ? side.set(half, 0, 0) : side.normalize(half);
    }

    /**
     * A piece of a picture that stands on this spot.
     *
     * @param way  where its upper end is, seen from its lower
     * @param half half its width
     * @param left where the piece is in the picture, with {@code right} from 0 to 1; it is always the whole height
     */
    void picture(Vector3f at, Vector3f way, float half, float left, float right, float clear) {
        picture(at, way, half, left, right, clear, 0xFFFFFF);
    }

    private void picture(Vector3f at, Vector3f way, float half, float left, float right, float clear, int color) {
        Vector3f side = across(new Vector3f(way).mul(0.5F).add(at), way, half);
        quad(new Vector3f(at).sub(side), left, 1, new Vector3f(at).add(side), right, 1, new Vector3f(at).add(way).add(side), right, 0, new Vector3f(at).add(way).sub(side), left, 0, color, clear, clear);
    }

    /** One flat before the eyes with its middle there, and turned like that, in radians. */
    void sprite(Vector3f at, float half, float turned, float left, float right, float clear) {
        sprite(at, half, turned, left, right, clear, 0xFFFFFF);
    }

    void sprite(Vector3f at, float half, float turned, float left, float right, float clear, int color) {
        Vector3f ahead = towards(at);
        Vector3f way = new Vector3f(up).sub(new Vector3f(ahead).mul(up.dot(ahead)));
        if (way.lengthSquared() < 1.0E-4F) way.set(0, 1, 0);
        way.normalize(2 * half).rotateAxis(turned, ahead.x, ahead.y, ahead.z);
        picture(new Vector3f(at).sub(way.x / 2, way.y / 2, way.z / 2), way, half, left, right, clear, color);
    }

    /** A straight line of one color, flat before the eyes. */
    void line(Vector3f from, Vector3f to, float wide, int color, float clear) {
        Vector3f way = new Vector3f(to).sub(from);
        Vector3f side = across(from, way, wide / 2);
        // A little longer than that, so that two of them meet at a corner.
        Vector3f more = new Vector3f(way).normalize(wide * 0.3F);
        quad(new Vector3f(from).sub(more).sub(side), 0, 1, new Vector3f(from).sub(more).add(side), 1, 1, new Vector3f(to).add(more).add(side), 1, 0, new Vector3f(to).add(more).sub(side), 0, 0, color, clear, clear);
    }

    /** A quad with a picture, seen from both sides. {@code clear} is how much of it is seen at its first two corners, and {@code then} at the others. */
    void quad(Vector3f a, float ua, float va, Vector3f b, float ub, float vb, Vector3f c, float uc, float vc, Vector3f d, float ud, float vd, int color, float clear, float then) {
        vertex(a, ua, va, color, clear);
        vertex(b, ub, vb, color, clear);
        vertex(c, uc, vc, color, then);
        vertex(d, ud, vd, color, then);
        vertex(d, ud, vd, color, then);
        vertex(c, uc, vc, color, then);
        vertex(b, ub, vb, color, clear);
        vertex(a, ua, va, color, clear);
    }

    private void vertex(Vector3f at, float u, float v, int color, float clear) {
        buffer.addVertex(pose, (at.x + MIDDLE) * TEXEL, at.y * TEXEL, (at.z + MIDDLE) * TEXEL).setColor(color >> 16 & 255, color >> 8 & 255, color & 255, Math.round(255 * Math.clamp(clear, 0, 1)))
                .setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }

    /** Light along a line that is weaker the farther from it, drawn with {@link FightEffects#LIGHT}. Its strength is the second at its far end. */
    void shine(Vector3f from, Vector3f to, float half, int color, float strength, float then) {
        Vector3f way = new Vector3f(to).sub(from);
        Vector3f side = across(new Vector3f(from).lerp(to, 0.5F), way, half);
        for (int turn = -1; turn <= 1; turn += 2) {
            Vector3f off = new Vector3f(side).mul(turn);
            Vector3f[] corners = {new Vector3f(from), new Vector3f(from).add(off), new Vector3f(to).add(off), new Vector3f(to)};
            float[] strengths = {strength, 0, 0, then};
            for (int i = 0; i < 4; i++) light(corners[i], color, strengths[i]);
            for (int i = 3; i >= 0; i--) light(corners[i], color, strengths[i]);
        }
    }

    private void light(Vector3f at, int color, float strength) {
        buffer.addVertex(pose, (at.x + MIDDLE) * TEXEL, at.y * TEXEL, (at.z + MIDDLE) * TEXEL).setColor(color >> 16 & 255, color >> 8 & 255, color & 255, Math.round(255 * Math.clamp(strength, 0, 1)));
    }
}
