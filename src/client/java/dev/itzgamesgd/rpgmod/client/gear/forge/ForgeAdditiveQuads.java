package dev.itzgamesgd.rpgmod.client.gear.forge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;

/**
 * Shared GPU additive quad helper ({@link RenderTypes#eyes}) for the Rune Forge PiP renderers.
 * Scales RGB and alpha by intensity so luminance-alpha textures composite additively inside PiP with zero dark box.
 */
final class ForgeAdditiveQuads {
    private static final int GRID = 6;
    private static final float EYE = 3.2F;

    private ForgeAdditiveQuads() {
    }

    /**
     * Submits a perspective-foreshortened circular texture lying flat on the forge stone floor.
     * Subdivided into a 6x6 mesh so UV projection stays perspective-accurate without affine warping.
     */
    static void floorPlane(PoseStack pose, SubmitNodeCollector collector, Identifier texture,
                           float radiusPx, float spinDeg, float tiltDeg, int rgb, float intensity, float zLayer) {
        if (intensity <= 0.008F || radiusPx <= 1.0F) return;
        float k = Mth.clamp(intensity, 0.0F, 1.35F);
        int r = Math.min(255, Math.round(((rgb >> 16) & 0xFF) * k));
        int g = Math.min(255, Math.round(((rgb >> 8) & 0xFF) * k));
        int b = Math.min(255, Math.round((rgb & 0xFF) * k));
        int a = Math.min(255, Math.round(255.0F * Mth.clamp(intensity, 0.0F, 1.0F)));

        float spinRad = spinDeg * Mth.DEG_TO_RAD;
        float cs = Mth.cos(spinRad);
        float sn = Mth.sin(spinRad);
        float tiltRad = tiltDeg * Mth.DEG_TO_RAD;
        float ct = Mth.cos(tiltRad);
        float st = Mth.sin(tiltRad);

        collector.submitCustomGeometry(pose, RenderTypes.eyes(texture), (at, buffer) -> {
            for (int iy = 0; iy < GRID; iy++) {
                float v0 = iy / (float) GRID;
                float v1 = (iy + 1) / (float) GRID;
                float ly0 = (v0 * 2.0F - 1.0F);
                float ly1 = (v1 * 2.0F - 1.0F);
                for (int ix = 0; ix < GRID; ix++) {
                    float u0 = ix / (float) GRID;
                    float u1 = (ix + 1) / (float) GRID;
                    float lx0 = (u0 * 2.0F - 1.0F);
                    float lx1 = (u1 * 2.0F - 1.0F);

                    emitFloorVertex(at, buffer, lx0, ly0, u0, v0, radiusPx, cs, sn, ct, st, zLayer, r, g, b, a);
                    emitFloorVertex(at, buffer, lx0, ly1, u0, v1, radiusPx, cs, sn, ct, st, zLayer, r, g, b, a);
                    emitFloorVertex(at, buffer, lx1, ly1, u1, v1, radiusPx, cs, sn, ct, st, zLayer, r, g, b, a);
                    emitFloorVertex(at, buffer, lx1, ly0, u1, v0, radiusPx, cs, sn, ct, st, zLayer, r, g, b, a);

                    // Back-face duplicate so winding order never culls in orthographic PiP
                    emitFloorVertex(at, buffer, lx1, ly0, u1, v0, radiusPx, cs, sn, ct, st, zLayer, r, g, b, a);
                    emitFloorVertex(at, buffer, lx1, ly1, u1, v1, radiusPx, cs, sn, ct, st, zLayer, r, g, b, a);
                    emitFloorVertex(at, buffer, lx0, ly1, u0, v1, radiusPx, cs, sn, ct, st, zLayer, r, g, b, a);
                    emitFloorVertex(at, buffer, lx0, ly0, u0, v0, radiusPx, cs, sn, ct, st, zLayer, r, g, b, a);
                }
            }
        });
    }

    private static void emitFloorVertex(PoseStack.Pose at, VertexConsumer buffer,
                                        float lx, float ly, float u, float v, float radiusPx,
                                        float cs, float sn, float ct, float st, float zLayer,
                                        int r, int g, int b, int a) {
        // Rotate on the horizontal floor plane
        float rx = lx * cs - ly * sn;
        float ry = lx * sn + ly * cs;
        // Tilt backwards into perspective depth (negative ry = top/farther, positive ry = bottom/nearer)
        float depth = ry * st;
        float persp = EYE / (EYE - depth);
        float px = rx * radiusPx * persp;
        float py = ry * ct * radiusPx * persp;
        buffer.addVertex(at, px, py, zLayer - depth * 0.2F)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightCoordsUtil.FULL_BRIGHT)
                .setNormal(at, 0.0F, 0.0F, 1.0F);
    }

    /** Submits a screen-aligned additive quad centered at {@code (cx, cy)} in PiP pixel coordinates. */
    static void quad(PoseStack pose, SubmitNodeCollector collector, Identifier texture,
                     float cx, float cy, float halfW, float halfH, float rotDeg, int rgb, float intensity, float zLayer) {
        if (intensity <= 0.008F || halfW <= 0.5F || halfH <= 0.5F) return;
        float k = Mth.clamp(intensity, 0.0F, 1.4F);
        int r = Math.min(255, Math.round(((rgb >> 16) & 0xFF) * k));
        int g = Math.min(255, Math.round(((rgb >> 8) & 0xFF) * k));
        int b = Math.min(255, Math.round((rgb & 0xFF) * k));
        int a = Math.min(255, Math.round(255.0F * Mth.clamp(intensity, 0.0F, 1.0F)));

        float rad = rotDeg * Mth.DEG_TO_RAD;
        float c = Mth.cos(rad);
        float s = Mth.sin(rad);

        float x0 = cx + (-halfW * c - -halfH * s);
        float y0 = cy + (-halfW * s + -halfH * c);
        float x1 = cx + (-halfW * c - halfH * s);
        float y1 = cy + (-halfW * s + halfH * c);
        float x2 = cx + (halfW * c - halfH * s);
        float y2 = cy + (halfW * s + halfH * c);
        float x3 = cx + (halfW * c - -halfH * s);
        float y3 = cy + (halfW * s + -halfH * c);

        collector.submitCustomGeometry(pose, RenderTypes.eyes(texture), (at, buffer) -> {
            v(at, buffer, x0, y0, zLayer, 0.0F, 0.0F, r, g, b, a);
            v(at, buffer, x1, y1, zLayer, 0.0F, 1.0F, r, g, b, a);
            v(at, buffer, x2, y2, zLayer, 1.0F, 1.0F, r, g, b, a);
            v(at, buffer, x3, y3, zLayer, 1.0F, 0.0F, r, g, b, a);

            v(at, buffer, x3, y3, zLayer, 1.0F, 0.0F, r, g, b, a);
            v(at, buffer, x2, y2, zLayer, 1.0F, 1.0F, r, g, b, a);
            v(at, buffer, x1, y1, zLayer, 0.0F, 1.0F, r, g, b, a);
            v(at, buffer, x0, y0, zLayer, 0.0F, 0.0F, r, g, b, a);
        });
    }

    private static void v(PoseStack.Pose at, VertexConsumer buffer,
                          float x, float y, float z, float u, float v, int r, int g, int b, int a) {
        buffer.addVertex(at, x, y, z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightCoordsUtil.FULL_BRIGHT)
                .setNormal(at, 0.0F, 0.0F, 1.0F);
    }
}
