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

/** Draws the tracker's arrow: a gold one under a slightly larger dark one, hanging overhead and seen from below. */
public final class TrackerArrow extends PictureInPictureRenderer<TrackerArrow.State> {
    /**
     * @param angle degrees clockwise from straight ahead, which is away from whoever looks
     * @param below degrees below it that it is seen from; 0 is from the side, 90 from straight below
     */
    public record State(float angle, float below, int x0, int y0, int x1, int y1) implements PictureInPictureRenderState {
        @Override
        public float scale() {
            return 15;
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
    /** Towards the light, for someone who looks at the screen: from the lower left and in front, so that its underside is the bright one. */
    private static final Vector3f LIGHT = new Vector3f(-0.35F, -0.75F, 0.55F).normalize();

    /** How far away it is looked at from; the nearer, the more its far end shrinks. */
    private static final float EYE = 2.6F;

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
        // As something overhead really is: its underside shows, and what is ahead is farther off, so smaller and lower on the
        // screen. Leaning it the other way, with ahead up, showed exactly what one that points backwards looks like.
        Quaternionf turn = new Quaternionf().rotateX((float) Math.toRadians(-state.below)).rotateY((float) Math.toRadians(-state.angle));
        collector.submitCustomGeometry(pose, RenderTypes.debugQuads(), (at, buffer) -> {
            plate(at, buffer, turn, LARGER, 0.02F, 0.2F, RIM);
            plate(at, buffer, turn, SHAPE, -0.24F, 0.02F, GOLD);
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
        Vector3f middle = new Vector3f();
        for (int i = 0; i < 4; i++) middle.add(corners[i][0] / 4, (i < 2 ? first : second) / 4, corners[i][1] / 4);
        if (normal.dot(new Vector3f(0, 0, EYE).sub(turn.transform(middle))) < 0) return;
        float light = 0.55F + 0.45F * Math.max(0, normal.dot(LIGHT));
        int shaded = ARGB.scaleRGB(color, light);
        for (int i = 0; i < 4; i++) {
            Vector3f p = turn.transform(new Vector3f(corners[i][0], i < 2 ? first : second, corners[i][1]));
            // Nearer parts are larger.
            float near = EYE / (EYE - p.z);
            // The picture's y goes down and its z away from whoever looks.
            buffer.addVertex(at, p.x * near, -p.y * near, -p.z).setColor(shaded);
        }
    }
}
