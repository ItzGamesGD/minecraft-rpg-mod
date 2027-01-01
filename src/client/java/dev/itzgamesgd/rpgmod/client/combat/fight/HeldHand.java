package dev.itzgamesgd.rpgmod.client.combat.fight;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The player's own hand around the grip of the class weapon, and the arm down to where it leaves the picture, as they see it
 * themselves. The game shows an arm only without anything in it, and a sword that cuts across the picture would float in the air.
 */
public final class HeldHand {
    /** Where the fist is from where the game holds things, in blocks. Must be what {@code GRIP_SEEN} in tools/items/build.py says of the first person. */
    private static final Vector3f FIST = new Vector3f(0.6F, 2.9F, -1).div(16);
    /** As large as the sword is, which is smaller in one's own view than in anybody's hand. */
    private static final float SIZE = 0.62F;
    /** Where the elbow is, for the one who looks: below the picture and to its side. */
    private static final Vector3f ELBOW = new Vector3f(1.2F, -0.86F, -0.36F);
    /** In the arm, from its joint: the middle of the fist, in sixteenths of a block, and how far it is from there to its other end. */
    private static final float FIST_ALONG = 8.4F;
    private static final float LONG = 10.4F;
    /** The joint in the model, and how far the game turns an arm that is drawn by itself. */
    private static final float JOINT_X = 5;
    private static final float JOINT_Y = 2;
    private static final float TURNED = 0.1F;

    /** What brings things before the eyes, before the game or a skill moves the hand. */
    private static final Matrix4f EYES = new Matrix4f();

    private HeldHand() {
    }

    /** Call it before anything has been moved. */
    public static void begins(PoseStack pose) {
        EYES.set(pose.last().pose());
    }

    /** @param pose as it is when the weapon is drawn, before its own model turns it into the fist */
    public static void draw(PoseStack pose, SubmitNodeCollector collector, int light, HumanoidArm arm) {
        Minecraft minecraft = Minecraft.getInstance();
        AbstractClientPlayer player = minecraft.player;
        if (player == null || player.isInvisible() || !(minecraft.getEntityRenderDispatcher().getRenderer(player) instanceof AvatarRenderer<?> body)) return;
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        Matrix4f seen = new Matrix4f(EYES).invert().mul(pose.last().pose());
        Vector3f fist = seen.transformPosition(new Vector3f(side * FIST.x, FIST.y, FIST.z));
        Vector3f along = new Vector3f(fist).sub(side * ELBOW.x, ELBOW.y, ELBOW.z);
        float far = along.length();
        along.div(far);
        // The flat of the hand goes along the grip.
        Vector3f grip = seen.transformDirection(HeldCut.restingTip(side));
        grip.sub(new Vector3f(along).mul(grip.dot(along)));
        if (grip.lengthSquared() < 1.0E-4F) grip.set(0, 0, 1).sub(new Vector3f(along).mul(along.z));
        grip.normalize();
        Matrix3f lies = new Matrix3f(new Vector3f(along).cross(grip), along, grip);
        // Long enough to leave the picture wherever the hand is.
        float stretched = Math.max(SIZE, far / (LONG / 16));
        pose.pushPose();
        pose.last().pose().set(EYES).translate(fist).rotate(new Quaternionf().setFromNormalized(lies)).scale(SIZE, stretched, SIZE)
                .translate(side / 16F, -FIST_ALONG / 16, 0).rotateZ(-side * TURNED).translate(side * JOINT_X / 16, -JOINT_Y / 16, 0);
        pose.last().normal().set(new Matrix3f(EYES)).mul(lies).rotateZ(-side * TURNED);
        var skin = player.getSkin().body().texturePath();
        if (side > 0) body.renderRightHand(pose, collector, light, skin, player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
        else body.renderLeftHand(pose, collector, light, skin, player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE));
        pose.popPose();
    }
}
