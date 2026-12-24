package dev.itzgamesgd.rpgmod.client.quest;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.util.ARGB;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draws the tracker's arrow: a gold one lying flat on a slightly larger dark one, seen from behind and above. */
public final class TrackerArrow extends PictureInPictureRenderer<TrackerArrow.State> {
    /**
     * @param angle degrees clockwise from pointing away from whoever looks
     * @param tilt  degrees above it that it is seen from; 0 is from the side, 90 from straight above
     */
    public record State(float angle, float tilt, int x0, int y0, int x1, int y1) implements PictureInPictureRenderState {
        @Override
        public float scale() {
            return 17;
        }

        @Override
        public ScreenRectangle scissorArea() {
            return null;
        }

        @Override
        public ScreenRectangle bounds() {
            return PictureInPictureRenderState.getBounds(x0, y0, x1, y1, null);
        }
    }

    private static final int GOLD = 0xFFFFC83C;
    private static final int RIM = 0xFF3A2410;
    /** Towards the light, for someone who looks at the screen: from the upper left and in front. */
    private static final Vector3f LIGHT = new Vector3f(-0.45F, 0.8F, 0.4F).normalize();

    /** The outline from the tip, clockwise from above. x is right, z is towards whoever looks. */
    private static final float[][] SHAPE = {{0, -1}, {0.72F, -0.05F}, {0.28F, -0.05F}, {0.28F, 0.85F}, {-0.28F, 0.85F}, {-0.28F, -0.05F}, {-0.72F, -0.05F}};
    private static final float[][] LARGER = {{0, -1.18F}, {0.92F, 0.05F}, {0.38F, 0.05F}, {0.38F, 0.95F}, {-0.38F, 0.95F}, {-0.38F, 0.05F}, {-0.92F, 0.05F}};

    @Override
    public Class<State> getRenderStateClass() {
        return State.class;
    }

    @Override
    protected String getTextureLabel() {
        return "rpgmod quest tracker";
    }

    @Override
    protected float getTranslateY(int height, int guiScale) {
        return height / 2.0F;
    }

    @Override
    protected void renderToTexture(State state, PoseStack pose, SubmitNodeCollector collector) {
        Quaternionf turn = new Quaternionf().rotateX((float) Math.toRadians(state.tilt)).rotateY((float) Math.toRadians(-state.angle));
        collector.submitCustomGeometry(pose, RenderTypes.debugQuads(), (at, buffer) -> {
            plate(at, buffer, turn, LARGER, -0.2F, -0.02F, RIM);
            plate(at, buffer, turn, SHAPE, -0.02F, 0.26F, GOLD);
        });
    }

    /** The shape as a slab between two heights. */
    private static void plate(PoseStack.Pose at, VertexConsumer buffer, Quaternionf turn, float[][] shape, float low, float high, int color) {
        for (float y : new float[] {low, high}) {
            Vector3f out = new Vector3f(0, y == high ? 1 : -1, 0);
            // The head as a quad with two corners in one place, then the shaft.
            face(at, buffer, turn, out, color, new float[][] {shape[0], shape[1], shape[6], shape[6]}, y, y);
            face(at, buffer, turn, out, color, new float[][] {shape[2], shape[3], shape[4], shape[5]}, y, y);
        }
        for (int i = 0; i < shape.length; i++) {
            float[] a = shape[i];
            float[] b = shape[(i + 1) % shape.length];
            Vector3f out = new Vector3f(a[1] - b[1], 0, b[0] - a[0]).normalize().negate();
            face(at, buffer, turn, out, color, new float[][] {a, b, b, a}, low, high);
        }
    }

    /** Four corners, the first two at one height and the others at the second. */
    private static void face(PoseStack.Pose at, VertexConsumer buffer, Quaternionf turn, Vector3f out, int color, float[][] corners, float first, float second) {
        Vector3f normal = turn.transform(out, new Vector3f());
        // Turned away from whoever looks.
        if (normal.z < 0) return;
        float light = 0.55F + 0.45F * Math.max(0, normal.dot(LIGHT));
        int shaded = ARGB.scaleRGB(color, light);
        for (int i = 0; i < 4; i++) {
            Vector3f p = turn.transform(new Vector3f(corners[i][0], i < 2 ? first : second, corners[i][1]));
            // Nearer parts are a little larger.
            float near = 1 / (1 - p.z * 0.16F);
            // The picture's y goes down and its z away from whoever looks.
            buffer.addVertex(at, p.x * near, -p.y * near, -p.z).setColor(shaded);
        }
    }
}
